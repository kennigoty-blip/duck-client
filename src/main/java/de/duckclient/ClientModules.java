package de.duckclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class ClientModules {
    public enum Feature {
        ESP,
        LIGHT_ESP,
        HUD,
        FLIGHT_ASSIST,
        MACE_OPTIMIZER,
        INVENTORY_TRACKER,
        WAYPOINT_MANAGER
    }

    public record LightSource(int x, int y, int z, int luminance, String blockName, int distance) {}

    private static final Map<Feature, Boolean> ENABLED = new EnumMap<>(Feature.class);
    private static final Map<Entity, Boolean> ORIGINAL_GLOW = new IdentityHashMap<>();
    private static final List<LightSource> LIGHT_SOURCES = new ArrayList<>();
    private static Map<String, Integer> lastInventory = null;
    private static boolean flightWasAlreadyActive = false;
    private static int inventoryTick = 0;
    private static int lightScanTick = 0;

    static {
        for (Feature feature : Feature.values()) {
            ENABLED.put(feature, false);
        }
    }

    private ClientModules() {}

    public static boolean isEnabled(Feature feature) {
        return ENABLED.getOrDefault(feature, false);
    }

    public static boolean toggle(Feature feature) {
        return setEnabled(feature, !isEnabled(feature));
    }

    public static boolean setEnabled(Feature feature, boolean enabled) {
        MinecraftClient client = MinecraftClient.getInstance();

        if (enabled && (feature == Feature.ESP || feature == Feature.LIGHT_ESP)
                && !client.isInSingleplayer()) {
            notifyPlayer("ESP-Module sind nur im Einzelspieler verfuegbar.");
            return false;
        }

        if (enabled && feature == Feature.FLIGHT_ASSIST) {
            if (client.player == null || !client.player.getAbilities().allowFlying) {
                notifyPlayer("Flight Assist benoetigt erlaubtes Fliegen (Creative/Spectator oder Server-Freigabe).");
                return false;
            }
            flightWasAlreadyActive = client.player.getAbilities().flying;
        }

        ENABLED.put(feature, enabled);

        if (!enabled && feature == Feature.ESP) {
            restoreGlow();
        }
        if (!enabled && feature == Feature.LIGHT_ESP) {
            LIGHT_SOURCES.clear();
            lightScanTick = 0;
        }
        if (!enabled && feature == Feature.FLIGHT_ASSIST) {
            stopFlight(client);
        }
        if (feature == Feature.INVENTORY_TRACKER) {
            lastInventory = enabled && client.player != null ? inventorySnapshot(client) : null;
            inventoryTick = 0;
        }

        notifyPlayer(featureName(feature) + (enabled ? " aktiviert." : " deaktiviert."));
        return true;
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            restoreGlow();
            LIGHT_SOURCES.clear();
            lastInventory = null;
            return;
        }

        if (isEnabled(Feature.ESP)) {
            if (!client.isInSingleplayer()) {
                ENABLED.put(Feature.ESP, false);
                restoreGlow();
            } else {
                updateSingleplayerEsp(client);
            }
        }

        if (isEnabled(Feature.LIGHT_ESP)) {
            if (!client.isInSingleplayer()) {
                ENABLED.put(Feature.LIGHT_ESP, false);
                LIGHT_SOURCES.clear();
                notifyPlayer("Light ESP wurde ausserhalb des Einzelspielers ausgeschaltet.");
            } else if (++lightScanTick >= 20) {
                lightScanTick = 0;
                scanLightSources(client);
            }
        }

        if (isEnabled(Feature.FLIGHT_ASSIST)) {
            if (!client.player.getAbilities().allowFlying) {
                ENABLED.put(Feature.FLIGHT_ASSIST, false);
                stopFlight(client);
                notifyPlayer("Flight Assist wurde ausgeschaltet: Fliegen ist nicht mehr erlaubt.");
            } else {
                client.player.getAbilities().flying = true;
            }
        }

        if (isEnabled(Feature.INVENTORY_TRACKER)) {
            inventoryTick++;
            if (inventoryTick >= 20) {
                inventoryTick = 0;
                checkInventory(client);
            }
        }
    }

    public static List<LightSource> lightSources() {
        return List.copyOf(LIGHT_SOURCES);
    }

    private static void scanLightSources(MinecraftClient client) {
        LIGHT_SOURCES.clear();
        BlockPos center = client.player.getBlockPos();
        List<LightSource> found = new ArrayList<>();
        int radius = 14;
        int verticalRadius = 8;

        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                if (!client.world.isChunkLoaded(x >> 4, z >> 4)) continue;

                for (int y = center.getY() - verticalRadius; y <= center.getY() + verticalRadius; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    int luminance = client.world.getBlockState(pos).getLuminance();
                    if (luminance <= 0) continue;

                    double distance = Math.sqrt(client.player.squaredDistanceTo(x + 0.5, y + 0.5, z + 0.5));
                    String id = Registries.BLOCK.getId(client.world.getBlockState(pos).getBlock()).toString();
                    String blockName = id.substring(id.indexOf(':') + 1).replace('_', ' ');
                    found.add(new LightSource(x, y, z, luminance, blockName, (int) Math.round(distance)));
                }
            }
        }

        found.sort(Comparator.comparingInt(LightSource::distance));
        LIGHT_SOURCES.addAll(found.subList(0, Math.min(8, found.size())));
    }

    private static void updateSingleplayerEsp(MinecraftClient client) {
        for (LivingEntity entity : client.world.getEntitiesByClass(
                LivingEntity.class,
                client.player.getBoundingBox().expand(64.0),
                entity -> entity != client.player
        )) {
            if (!ORIGINAL_GLOW.containsKey(entity)) {
                ORIGINAL_GLOW.put(entity, entity.isGlowing());
            }
            if (!entity.isGlowing()) {
                entity.setGlowing(true);
            }
        }
    }

    private static void restoreGlow() {
        for (Map.Entry<Entity, Boolean> entry : ORIGINAL_GLOW.entrySet()) {
            entry.getKey().setGlowing(entry.getValue());
        }
        ORIGINAL_GLOW.clear();
    }

    private static void stopFlight(MinecraftClient client) {
        if (client.player != null && !flightWasAlreadyActive && client.player.getAbilities().allowFlying) {
            client.player.getAbilities().flying = false;
        }
        flightWasAlreadyActive = false;
    }

    private static void checkInventory(MinecraftClient client) {
        Map<String, Integer> now = inventorySnapshot(client);
        if (lastInventory != null) {
            Map<String, Integer> all = new HashMap<>(lastInventory);
            now.forEach((key, value) -> all.putIfAbsent(key, 0));
            for (String itemId : all.keySet()) {
                int before = lastInventory.getOrDefault(itemId, 0);
                int after = now.getOrDefault(itemId, 0);
                int difference = after - before;
                if (difference != 0) {
                    String itemName = itemId.substring(itemId.indexOf(':') + 1).replace('_', ' ');
                    String sign = difference > 0 ? "+" : "";
                    client.player.sendMessage(Text.literal("§e[DUCK] §f" + sign + difference + " " + itemName), true);
                }
            }
        }
        lastInventory = now;
    }

    private static Map<String, Integer> inventorySnapshot(MinecraftClient client) {
        Map<String, Integer> counts = new HashMap<>();
        if (client.player == null) return counts;

        for (int slot = 0; slot < client.player.getInventory().size(); slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (!stack.isEmpty()) {
                String id = Registries.ITEM.getId(stack.getItem()).toString();
                counts.merge(id, stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    private static void notifyPlayer(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.literal("§e[DUCK] §f" + message), true);
        }
    }

    private static String featureName(Feature feature) {
        return switch (feature) {
            case ESP -> "Singleplayer ESP";
            case LIGHT_ESP -> "Light ESP";
            case HUD -> "Clean HUD";
            case FLIGHT_ASSIST -> "Flight Assist";
            case MACE_OPTIMIZER -> "Mace Optimizer";
            case INVENTORY_TRACKER -> "Inventory Tracker";
            case WAYPOINT_MANAGER -> "Waypoint Manager";
        };
    }
}
