package de.duckclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

public final class DuckHud {
    private DuckHud() {}

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;

        List<String> lines = new ArrayList<>();

        if (ClientModules.isEnabled(ClientModules.Feature.HUD)) {
            var pos = client.player.getBlockPos();
            lines.add("XYZ  " + pos.getX() + "  " + pos.getY() + "  " + pos.getZ());
            lines.add("FPS  " + client.getCurrentFps());
        }

        if (ClientModules.isEnabled(ClientModules.Feature.LIGHT_ESP)) {
            List<ClientModules.LightSource> sources = ClientModules.lightSources();
            lines.add("LIGHT ESP  " + ClientModules.lightSourceCount() + " Lichtquellen");
            if (sources.isEmpty()) {
                lines.add("Keine im Umkreis gefunden");
            } else {
                for (int i = 0; i < Math.min(5, sources.size()); i++) {
                    ClientModules.LightSource source = sources.get(i);
                    lines.add(source.blockName() + "  " + source.x() + " " + source.y() + " " + source.z()
                            + "  (" + source.distance() + "m)");
                }
            }
        }

        if (ClientModules.isEnabled(ClientModules.Feature.STORAGE_ESP)) {
            List<ClientModules.StorageContainer> containers = ClientModules.storageContainers();
            lines.add("STORAGE ESP  " + ClientModules.storageContainerCount() + " Kisten/Barrels");
            if (containers.isEmpty()) {
                lines.add("Noch keine Container gefunden");
            } else {
                for (int i = 0; i < Math.min(6, containers.size()); i++) {
                    ClientModules.StorageContainer container = containers.get(i);
                    lines.add(container.type() + "  X " + container.x() + " Y " + container.y()
                            + " Z " + container.z() + "  (" + container.distance() + "m)");
                }
            }
        }

        if (ClientModules.isEnabled(ClientModules.Feature.SUS_CHUNKS)) {
            List<ClientModules.SusBlock> suspects = ClientModules.susBlocks();
            lines.add("SUS-CHUNKS  " + ClientModules.susBlockCount() + " Hinweise in "
                    + ClientModules.susChunkCount() + " Chunks");
            if (suspects.isEmpty()) {
                lines.add("Keine verdaechtigen Blocktypen gefunden");
            } else {
                for (int i = 0; i < Math.min(5, suspects.size()); i++) {
                    ClientModules.SusBlock block = suspects.get(i);
                    lines.add(block.blockName() + "  X " + block.x() + " Y " + block.y()
                            + " Z " + block.z() + "  (" + block.distance() + "m)");
                }
            }
        }

        if (ClientModules.isEnabled(ClientModules.Feature.MACE_OPTIMIZER)
                && client.player.getMainHandStack().isOf(Items.MACE)) {
            lines.add("MACE  Fall " + String.format(java.util.Locale.ROOT, "%.1f", client.player.fallDistance) + " blocks");
        }

        if (ClientModules.isEnabled(ClientModules.Feature.WAYPOINT_MANAGER) && !Waypoints.all().isEmpty()) {
            Waypoints.Point point = Waypoints.all().get(Waypoints.all().size() - 1);
            double distance = Math.sqrt(client.player.squaredDistanceTo(point.x() + 0.5, point.y() + 0.5, point.z() + 0.5));
            lines.add("WAYPOINT  " + Math.round(distance) + " blocks");
        }

        if (lines.isEmpty()) return;

        int x = 10;
        int y = 10;
        int width = 280;
        int height = 12 + lines.size() * 13;

        context.fill(x, y, x + width, y + height, 0xB90A0C10);
        context.fill(x, y, x + 3, y + height, 0xFFFFD21C);
        context.drawTextWithShadow(client.textRenderer, "DUCK CLIENT", x + 10, y + 5, 0xFFFFD21C);

        int lineY = y + 19;
        for (String line : lines) {
            context.drawTextWithShadow(client.textRenderer, line, x + 10, lineY, 0xFFF0F0F0);
            lineY += 13;
        }
    }
}
