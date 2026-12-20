package de.duckclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

public final class ClientModules {
    public enum Feature {
        ESP,
        HUD,
        FLIGHT_ASSIST,
        MACE_OPTIMIZER,
        INVENTORY_TRACKER,
        WAYPOINT_MANAGER
    }

    private static final Map<Feature, Boolean> ENABLED = new EnumMap<>(Feature.class);
    private static final Map<Entity, Boolean> ORIGINAL_GLOW = new IdentityHashMap<>();
    private static Map<String, Integer> lastInventory = null;
    private static boolean flightWasAlreadyActive = false;
    private static int inventoryTick = 0;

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

        if (enabled && feature == Feature.ESP && !client.isInSingleplayer()) {
            notifyPlayer("ESP ist zum Schutz fairer Multiplayer-Server nur im Einzelspieler verfügbar.");
            return false;
        }

        if (enabled && feature == Feature.FLIGHT_ASSIST) {
            if (client.player == null || !client.player.getAbilities().allowFlying) {
                notifyPlayer("Flight Assist benötigt erlaubtes Fliegen (Creative/Spectator oder Server-Freigabe).");
                return false;
            }
            flightWasAlreadyActive = client.player.getAbilities().flying;
        }

        ENABLED.put(feature, enabled);

        if (!enabled && feature == Feature.ESP) {
            restoreGlow();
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
            case HUD -> "Clean HUD";
            case FLIGHT_ASSIST -> "Flight Assist";
            case MACE_OPTIMIZER -> "Mace Optimizer";
            case INVENTORY_TRACKER -> "Inventory Tracker";
            case WAYPOINT_MANAGER -> "Waypoint Manager";
        };
    }
}
