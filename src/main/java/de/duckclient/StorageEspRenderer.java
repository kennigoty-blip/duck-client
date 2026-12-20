package de.duckclient;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.util.math.Vec3d;

public final class StorageEspRenderer {
    private static final int RED = 0xFFFF3030;
    private static final float LINE_WIDTH = 2.0F;

    private StorageEspRenderer() {}

    public static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!ClientModules.isEnabled(ClientModules.Feature.STORAGE_ESP)
                || !client.isInSingleplayer()
                || client.player == null
                || client.world == null) {
            return;
        }

        var containers = ClientModules.storageContainers();
        if (containers.isEmpty()) return;

        var matrices = context.matrices();
        if (matrices == null || context.consumers() == null) return;

        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        matrices.push();
        matrices.translate(-camera.x, -camera.y, -camera.z);

        var vertices = context.consumers().getBuffer(RenderLayers.LINES);
        for (ClientModules.StorageContainer container : containers) {
            VertexRendering.drawOutline(
                    matrices,
                    vertices,
                    VoxelShapes.fullCube(),
                    container.x(),
                    container.y(),
                    container.z(),
                    RED,
                    LINE_WIDTH
            );
        }

        matrices.pop();
    }
}
