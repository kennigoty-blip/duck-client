package de.duckclient;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;

public final class SusChunksRenderer {
    private static final int BLUE = 0xFF299BFF;
    private static final float LINE_WIDTH = 2.0F;

    private SusChunksRenderer() {}

    public static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!ClientModules.isEnabled(ClientModules.Feature.SUS_CHUNKS)
                || !client.isInSingleplayer()
                || client.player == null
                || client.world == null) {
            return;
        }

        var suspects = ClientModules.susBlocks();
        if (suspects.isEmpty()) return;

        var matrices = context.matrices();
        if (matrices == null || context.consumers() == null) return;

        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        matrices.push();
        matrices.translate(-camera.x, -camera.y, -camera.z);

        var vertices = context.consumers().getBuffer(RenderLayers.LINES);
        for (ClientModules.SusBlock block : suspects) {
            VertexRendering.drawOutline(
                    matrices,
                    vertices,
                    VoxelShapes.fullCube(),
                    block.x(),
                    block.y(),
                    block.z(),
                    BLUE,
                    LINE_WIDTH
            );
        }

        matrices.pop();
    }
}
