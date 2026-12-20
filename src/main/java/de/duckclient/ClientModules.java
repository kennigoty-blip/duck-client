package de.duckclient;

import net.minecraft.block.EnderChestBlock;
import net.minecraft.inventory.Inventory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class ClientModules {
    public enum Feature {
        ESP,
        LIGHT_ESP,
        STORAGE_ESP,
        HUD,
        FLIGHT_ASSIST,
        MACE_OPTIMIZER,
        INVENTORY_TRACKER,
        WAYPOINT_MANAGER,
        AH_PRICE_HELPER,
        WEATHER_CHANGER,
        INVIS_PARTICLES,
        SUS_CHUNKS
    }

    public record LightSource(int x, int y, int z, int luminance, String blockName, int distance) {}
    public record StorageContainer(int x, int y, int z, int distance, String type) {}
    public record SusBlock(int x, int y, int z, int distance, String blockName, int score) {}
    private record ChunkScanResult(int generation, long key, List<LightSource> lights, List<StorageContainer> containers, List<SusBlock> suspects) {}

    private static final Map<Feature, Boolean> ENABLED = new EnumMap<>(Feature.class);
    private static final Map<Entity, Boolean> ORIGINAL_GLOW = new IdentityHashMap<>();
    private static final Map<Long, List<LightSource>> LIGHT_SOURCES_BY_CHUNK = new HashMap<>();
    private static final Map<Long, List<StorageContainer>> STORAGE_CONTAINERS_BY_CHUNK = new HashMap<>();
    private static final Map<Long, List<SusBlock>> SUS_BLOCKS_BY_CHUNK = new HashMap<>();
    private static final Deque<Long> LIGHT_SCAN_QUEUE = new ArrayDeque<>();
    private static final Set<Long> SCANNED_CHUNKS = new HashSet<>();
    private static final Set<Long> QUEUED_CHUNKS = new HashSet<>();
    private static final ConcurrentLinkedQueue<ChunkScanResult> COMPLETED_SCANS = new ConcurrentLinkedQueue<>();
    private static int scanGeneration = 0;

    private static Map<String, Integer> lastInventory = null;
    private static boolean flightWasAlreadyActive = false;
    private static int inventoryTick = 0;
    private static int lightDiscoveryTick = 0;
    private static int lightRefreshTick = 0;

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

        if (enabled && (feature == Feature.ESP || feature == Feature.LIGHT_ESP || feature == Feature.STORAGE_ESP || feature == Feature.INVIS_PARTICLES || feature == Feature.SUS_CHUNKS)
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
        if (feature == Feature.LIGHT_ESP || feature == Feature.STORAGE_ESP || feature == Feature.SUS_CHUNKS) {
            if (enabled && client.player != null && client.world != null) {
                if (LIGHT_SCAN_QUEUE.isEmpty() && SCANNED_CHUNKS.isEmpty()) {
                    resetLightScan();
                }
                discoverLightChunks(client);
            } else if (!isEnabled(Feature.LIGHT_ESP) && !isEnabled(Feature.STORAGE_ESP) && !isEnabled(Feature.SUS_CHUNKS)) {
                resetLightScan();
            }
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
            resetLightScan();
            lastInventory = null;
            return;
        }

        applyCompletedChunkScans();
        AuctionHouseTracker.tick(client);

        if (isEnabled(Feature.WEATHER_CHANGER)) {
            spawnLocalRain(client);
        }
        if (isEnabled(Feature.INVIS_PARTICLES)) {
            if (!client.isInSingleplayer()) {
                ENABLED.put(Feature.INVIS_PARTICLES, false);
                notifyPlayer("Invis Particles ist nur im Einzelspieler verfuegbar.");
            } else {
                showInvisiblePlayers(client);
            }
        }

        if (isEnabled(Feature.ESP)) {
            if (!client.isInSingleplayer()) {
                ENABLED.put(Feature.ESP, false);
                restoreGlow();
            } else {
                updateSingleplayerEsp(client);
            }
        }

        if (isEnabled(Feature.LIGHT_ESP) || isEnabled(Feature.STORAGE_ESP) || isEnabled(Feature.SUS_CHUNKS)) {
            if (!client.isInSingleplayer()) {
                ENABLED.put(Feature.LIGHT_ESP, false);
                ENABLED.put(Feature.STORAGE_ESP, false);
                ENABLED.put(Feature.SUS_CHUNKS, false);
                resetLightScan();
                notifyPlayer("Light ESP und Storage ESP sind nur im Einzelspieler verfuegbar.");
            } else {
                if (++lightDiscoveryTick >= 20) {
                    lightDiscoveryTick = 0;
                    discoverLightChunks(client);
                }

                // Scan one loaded chunk per tick, including its full vertical world height.
                if (!LIGHT_SCAN_QUEUE.isEmpty()) {
                    scanNextLightChunk(client);
                }

                // Refresh occasionally to notice containers or lights being placed/removed.
                if (LIGHT_SCAN_QUEUE.isEmpty() && ++lightRefreshTick >= 1200) {
                    lightRefreshTick = 0;
                    SCANNED_CHUNKS.clear();
                    discoverLightChunks(client);
                }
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
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return List.of();

        List<LightSource> all = new ArrayList<>();
        for (List<LightSource> chunkSources : LIGHT_SOURCES_BY_CHUNK.values()) {
            for (LightSource source : chunkSources) {
                int distance = (int) Math.round(Math.sqrt(client.player.squaredDistanceTo(
                        source.x() + 0.5, source.y() + 0.5, source.z() + 0.5)));
                all.add(new LightSource(source.x(), source.y(), source.z(),
                        source.luminance(), source.blockName(), distance));
            }
        }

        all.sort(Comparator.comparingInt(LightSource::distance));
        // A practical rendering cap avoids hundreds or thousands of outlines slowing down the game.
        return List.copyOf(all.subList(0, Math.min(800, all.size())));
    }

    public static int lightSourceCount() {
        int count = 0;
        for (List<LightSource> chunkSources : LIGHT_SOURCES_BY_CHUNK.values()) {
            count += chunkSources.size();
        }
        return count;
    }

    public static List<StorageContainer> storageContainers() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return List.of();

        List<StorageContainer> all = new ArrayList<>();
        for (List<StorageContainer> chunkContainers : STORAGE_CONTAINERS_BY_CHUNK.values()) {
            for (StorageContainer container : chunkContainers) {
                int distance = (int) Math.round(Math.sqrt(client.player.squaredDistanceTo(
                        container.x() + 0.5, container.y() + 0.5, container.z() + 0.5)));
                all.add(new StorageContainer(container.x(), container.y(), container.z(), distance, container.type()));
            }
        }
        all.sort(Comparator.comparingInt(StorageContainer::distance));
        return List.copyOf(all.subList(0, Math.min(1000, all.size())));
    }

    public static int storageContainerCount() {
        int count = 0;
        for (List<StorageContainer> containers : STORAGE_CONTAINERS_BY_CHUNK.values()) {
            count += containers.size();
        }
        return count;
    }

    public static List<SusBlock> susBlocks() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return List.of();

        List<SusBlock> all = new ArrayList<>();
        for (List<SusBlock> chunkBlocks : SUS_BLOCKS_BY_CHUNK.values()) {
            for (SusBlock block : chunkBlocks) {
                int distance = (int) Math.round(Math.sqrt(client.player.squaredDistanceTo(
                        block.x() + 0.5, block.y() + 0.5, block.z() + 0.5)));
                all.add(new SusBlock(block.x(), block.y(), block.z(), distance, block.blockName(), block.score()));
            }
        }
        all.sort(Comparator.comparingInt(SusBlock::distance).thenComparing(Comparator.comparingInt(SusBlock::score).reversed()));
        return List.copyOf(all.subList(0, Math.min(1500, all.size())));
    }

    public static int susBlockCount() {
        int count = 0;
        for (List<SusBlock> blocks : SUS_BLOCKS_BY_CHUNK.values()) count += blocks.size();
        return count;
    }

    public static int susChunkCount() {
        int count = 0;
        for (List<SusBlock> blocks : SUS_BLOCKS_BY_CHUNK.values()) {
            if (!blocks.isEmpty()) count++;
        }
        return count;
    }

    private static int suspicionScore(String blockId) {
        String path = blockId.substring(blockId.indexOf(':') + 1);

        // Functional/player-built blocks are stronger signals than decorative masonry.
        if (path.contains("torch") || path.contains("lantern") || path.contains("rail")
                || path.contains("ladder") || path.contains("redstone")
                || path.contains("repeater") || path.contains("comparator")
                || path.contains("lever") || path.contains("button")
                || path.contains("piston") || path.contains("observer")
                || path.contains("dispenser") || path.contains("dropper")
                || path.contains("hopper") || path.contains("crafting_table")
                || path.contains("furnace") || path.contains("barrel")
                || path.contains("chest") || path.contains("shulker_box")
                || path.contains("door") || path.contains("trapdoor")
                || path.contains("sign") || path.contains("banner")
                || path.equals("bed") || path.endsWith("_bed") || path.contains("glass")
                || path.contains("concrete") || path.contains("terracotta")) {
            return 5;
        }

        if (path.contains("cobblestone") || path.contains("cobbled_deepslate")
                || path.contains("stone_bricks") || path.contains("deepslate_bricks")
                || path.contains("deepslate_tiles") || path.contains("polished_deepslate")
                || path.contains("chiseled_deepslate") || path.contains("mossy_stone")
                || path.contains("cracked_stone") || path.contains("cracked_deepslate")) {
            return 2;
        }

        // Include common modded utility/storage blocks, but avoid treating plain stone/deepslate
        // as proof of player placement: their block state has no placement history.
        if (!blockId.startsWith("minecraft:") &&
                (path.contains("machine") || path.contains("storage") || path.contains("crate")
                        || path.contains("controller") || path.contains("pipe"))) {
            return 4;
        }

        return 0;
    }

    private static void resetLightScan() {
        LIGHT_SOURCES_BY_CHUNK.clear();
        STORAGE_CONTAINERS_BY_CHUNK.clear();
        SUS_BLOCKS_BY_CHUNK.clear();
        scanGeneration++;
        COMPLETED_SCANS.clear();
        LIGHT_SCAN_QUEUE.clear();
        SCANNED_CHUNKS.clear();
        QUEUED_CHUNKS.clear();
        lightDiscoveryTick = 0;
        lightRefreshTick = 0;
    }

    private static void discoverLightChunks(MinecraftClient client) {
        if (client.player == null || client.world == null) return;

        int viewDistanceChunks = Math.max(2, client.options.getClampedViewDistance());
        int centerChunkX = client.player.getBlockPos().getX() >> 4;
        int centerChunkZ = client.player.getBlockPos().getZ() >> 4;
        Set<Long> inRange = new HashSet<>();
        List<Long> pending = new ArrayList<>();

        for (int dx = -viewDistanceChunks; dx <= viewDistanceChunks; dx++) {
            for (int dz = -viewDistanceChunks; dz <= viewDistanceChunks; dz++) {
                if (dx * dx + dz * dz > viewDistanceChunks * viewDistanceChunks) continue;

                int chunkX = centerChunkX + dx;
                int chunkZ = centerChunkZ + dz;
                if (!client.world.isChunkLoaded(chunkX, chunkZ)) continue;

                long key = chunkKey(chunkX, chunkZ);
                inRange.add(key);
                if (!SCANNED_CHUNKS.contains(key) && QUEUED_CHUNKS.add(key)) {
                    pending.add(key);
                }
            }
        }

        // Discard cached chunks that have moved outside the current render-distance circle.
        LIGHT_SOURCES_BY_CHUNK.keySet().retainAll(inRange);
        STORAGE_CONTAINERS_BY_CHUNK.keySet().retainAll(inRange);
        SUS_BLOCKS_BY_CHUNK.keySet().retainAll(inRange);
        SCANNED_CHUNKS.retainAll(inRange);
        LIGHT_SCAN_QUEUE.removeIf(key -> !inRange.contains(key));
        QUEUED_CHUNKS.retainAll(inRange);

        pending.sort(Comparator.comparingLong(key -> {
            int x = chunkX(key) - centerChunkX;
            int z = chunkZ(key) - centerChunkZ;
            return (long) x * x + (long) z * z;
        }));
        LIGHT_SCAN_QUEUE.addAll(pending);
    }

    private static void scanNextLightChunk(MinecraftClient client) {
        Long key = LIGHT_SCAN_QUEUE.pollFirst();
        if (key == null) return;

        int chunkX = chunkX(key);
        int chunkZ = chunkZ(key);
        var server = client.getServer();
        if (server == null || client.world == null) {
            QUEUED_CHUNKS.remove(key);
            return;
        }

        int generation = scanGeneration;
        var dimensionKey = client.world.getRegistryKey();

        // Read the authoritative local singleplayer world on the integrated-server thread.
        // This avoids relying on client-side render/visibility substitutions made by local mods.
        try {
            server.execute(() -> {
                List<LightSource> foundLights = new ArrayList<>();
                List<StorageContainer> foundContainers = new ArrayList<>();
                List<SusBlock> foundSuspects = new ArrayList<>();

                try {
                    var serverWorld = server.getWorld(dimensionKey);
                    if (serverWorld != null) {
                        var chunk = serverWorld.getChunkManager().getWorldChunk(chunkX, chunkZ);
                        if (chunk != null) {
                            int bottomY = serverWorld.getBottomY();
                            int topY = bottomY + serverWorld.getHeight() - 1;
                            BlockPos.Mutable pos = new BlockPos.Mutable();

                            for (int localX = 0; localX < 16; localX++) {
                                int x = (chunkX << 4) + localX;
                                for (int localZ = 0; localZ < 16; localZ++) {
                                    int z = (chunkZ << 4) + localZ;
                                    for (int y = bottomY; y <= topY; y++) {
                                        pos.set(x, y, z);
                                        var state = chunk.getBlockState(pos);

                                        String blockId = Registries.BLOCK.getId(state.getBlock()).toString();
                                        int suspicion = suspicionScore(blockId);
                                        if (suspicion > 0) {
                                            String blockName = blockId.substring(blockId.indexOf(':') + 1).replace('_', ' ');
                                            foundSuspects.add(new SusBlock(x, y, z, 0, blockName, suspicion));
                                        }

                                        if (state.getBlock() instanceof EnderChestBlock) {
                                            foundContainers.add(new StorageContainer(x, y, z, 0, "Endertruhe"));
                                        } else if (state.hasBlockEntity()) {
                                            var blockEntity = chunk.getBlockEntity(pos);
                                            if (blockEntity instanceof Inventory inventory && inventory.size() > 0) {
                                                String id = Registries.BLOCK.getId(state.getBlock()).getPath();
                                                String type = id.replace('_', ' ');
                                                foundContainers.add(new StorageContainer(x, y, z, 0, type));
                                            }
                                        }

                                        int luminance = state.getLuminance();
                                        if (luminance > 0) {
                                            String id = Registries.BLOCK.getId(state.getBlock()).toString();
                                            String blockName = id.substring(id.indexOf(':') + 1).replace('_', ' ');
                                            foundLights.add(new LightSource(x, y, z, luminance, blockName, 0));
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    // A chunk that cannot be inspected is skipped; the client will retry on a later refresh.
                }

                COMPLETED_SCANS.add(new ChunkScanResult(
                        generation, key, List.copyOf(foundLights), List.copyOf(foundContainers), List.copyOf(foundSuspects)
                ));
            });
        } catch (RuntimeException exception) {
            QUEUED_CHUNKS.remove(key);
        }
    }

    private static void applyCompletedChunkScans() {
        ChunkScanResult result;
        while ((result = COMPLETED_SCANS.poll()) != null) {
            if (result.generation() != scanGeneration) continue;
            if (!QUEUED_CHUNKS.contains(result.key())) continue;

            LIGHT_SOURCES_BY_CHUNK.put(result.key(), result.lights());
            STORAGE_CONTAINERS_BY_CHUNK.put(result.key(), result.containers());
            SUS_BLOCKS_BY_CHUNK.put(result.key(), result.suspects());
            SCANNED_CHUNKS.add(result.key());
            QUEUED_CHUNKS.remove(result.key());
        }
    }

    private static long chunkKey(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static int chunkX(long key) {
        return (int) (key >> 32);
    }

    private static int chunkZ(long key) {
        return (int) key;
    }


    private static void spawnLocalRain(MinecraftClient client) {
        if (client.world == null || client.player == null) return;
        var random = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < 5; i++) {
            double x = client.player.getX() + random.nextDouble(-12.0, 12.0);
            double z = client.player.getZ() + random.nextDouble(-12.0, 12.0);
            double y = client.player.getY() + random.nextDouble(7.0, 13.0);
            client.world.addParticleClient(ParticleTypes.RAIN, x, y, z, 0.0, -0.75, 0.0);
        }
    }

    private static void showInvisiblePlayers(MinecraftClient client) {
        if (client.world == null || client.player == null) return;
        var random = java.util.concurrent.ThreadLocalRandom.current();
        for (var target : client.world.getPlayers()) {
            if (target == client.player || !target.isInvisible()) continue;
            if (client.player.squaredDistanceTo(target) > 64.0 * 64.0) continue;

            for (int i = 0; i < 3; i++) {
                double x = target.getX() + random.nextDouble(-0.45, 0.45);
                double y = target.getY() + random.nextDouble(0.1, 1.8);
                double z = target.getZ() + random.nextDouble(-0.45, 0.45);
                client.world.addImportantParticleClient(ParticleTypes.END_ROD, x, y, z, 0.0, 0.015, 0.0);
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
            case LIGHT_ESP -> "Light ESP";
            case STORAGE_ESP -> "Storage ESP";
            case HUD -> "Clean HUD";
            case FLIGHT_ASSIST -> "Flight Assist";
            case MACE_OPTIMIZER -> "Mace Optimizer";
            case INVENTORY_TRACKER -> "Inventory Tracker";
            case WAYPOINT_MANAGER -> "Waypoint Manager";
            case AH_PRICE_HELPER -> "AH Price Helper";
            case WEATHER_CHANGER -> "Weather Changer";
            case INVIS_PARTICLES -> "Invis Particles";
            case SUS_CHUNKS -> "Sus-Chunks";
        };
    }
}
