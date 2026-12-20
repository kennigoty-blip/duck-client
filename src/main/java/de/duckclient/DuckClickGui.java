package de.duckclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class DuckClickGui extends Screen {
    private static final int YELLOW = 0xFFFFD21C;
    private static final int PANEL = 0xF0181818;

    public DuckClickGui() {
        super(Text.literal("DUCK CLIENT"));
    }

    @Override
    protected void init() {
        int left = this.width / 2 - 115;
        int top = this.height / 2 - 92;

        addDrawableChild(ButtonWidget.builder(Text.literal("Auktionshaus öffnen (/ah)"), button -> {
            if (client != null && client.player != null) {
                client.player.networkHandler.sendChatCommand("ah");
                client.setScreen(null);
            }
        }).dimensions(left + 10, top + 36, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Wegpunkt speichern"), button ->
                DuckClient.saveWaypoint()
        ).dimensions(left + 10, top + 62, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Letzten Wegpunkt löschen"), button ->
                Waypoints.removeLast()
        ).dimensions(left + 10, top + 88, 210, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Schließen"), button ->
                close()
        ).dimensions(left + 10, top + 140, 210, 20).build());
    }

    // Draw our own background here. Screen.render() calls this exactly once,
    // then renders the buttons. This avoids triggering vanilla background blur twice.
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        int left = this.width / 2 - 115;
        int top = this.height / 2 - 92;

        context.fill(left, top, left + 230, top + 184, PANEL);
        context.fill(left, top, left + 230, top + 3, YELLOW);
        context.drawCenteredTextWithShadow(textRenderer, "DUCK CLIENT", this.width / 2, top + 12, YELLOW);
        context.drawTextWithShadow(textRenderer, "Minecraft 1.21.11 | Fabric", left + 10, top + 112, 0xFFFFFFFF);

        int lineY = top + 124;
        context.drawTextWithShadow(textRenderer, "Wegpunkte: " + Waypoints.all().size(), left + 10, lineY, 0xFFE0E0E0);
        if (!Waypoints.all().isEmpty()) {
            context.drawTextWithShadow(textRenderer, "Letzter: " + Waypoints.all().get(Waypoints.all().size() - 1),
                    left + 10, lineY + 12, 0xFFFFD21C);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
