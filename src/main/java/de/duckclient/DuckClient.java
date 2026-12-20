package de.duckclient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class DuckClient implements ClientModInitializer {
    public static final String MOD_ID = "duckclient";
    private static KeyBinding openGuiKey;

    @Override
    public void onInitializeClient() {
        openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.duckclient.open_gui",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_M,
                KeyBinding.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientModules.tick(client);
            while (openGuiKey.wasPressed()) {
                if (client.player != null) {
                    client.setScreen(new DuckClickGui());
                }
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> DuckHud.render(drawContext));
        WorldRenderEvents.AFTER_ENTITIES.register(LightEspRenderer::render);
        WorldRenderEvents.AFTER_ENTITIES.register(StorageEspRenderer::render);
        WorldRenderEvents.AFTER_ENTITIES.register(SusChunksRenderer::render);
    }

    public static void saveWaypoint() {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.player == null) return;
        var pos = client.player.getBlockPos();
        Waypoints.add(pos.getX(), pos.getY(), pos.getZ());
        client.player.sendMessage(Text.literal("§e[DUCK] §fWegpunkt gespeichert."), true);
    }
}
