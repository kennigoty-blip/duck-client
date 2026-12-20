package de.duckclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;

public final class AuctionPriceScreen extends Screen {
    private int scroll;

    public AuctionPriceScreen() {
        super(Text.literal("DUCK CLIENT - AH PREISE"));
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xE9080A0E);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        int panelWidth = Math.min(720, width - 32);
        int panelHeight = Math.min(500, height - 32);
        int x = (width - panelWidth) / 2;
        int y = (height - panelHeight) / 2;

        context.fill(x, y, x + panelWidth, y + panelHeight, 0xFF11141B);
        context.fill(x, y, x + panelWidth, y + 3, 0xFFFFD21C);
        context.drawTextWithShadow(textRenderer, "DUCK CLIENT  /  AUCTION HOUSE", x + 20, y + 16, 0xFFFFD21C);
        context.drawTextWithShadow(textRenderer, "Nach sichtbarem Kaufpreis sortiert", x + 20, y + 32, 0xFFADB4C0);

        List<AuctionHouseTracker.Listing> entries = AuctionHouseTracker.listings();
        context.drawTextWithShadow(textRenderer, AuctionHouseTracker.status(), x + 20, y + 53, 0xFFE5E8ED);

        int rowTop = y + 82;
        int rowHeight = 17;
        int visibleRows = Math.max(1, (panelHeight - 108) / rowHeight);
        int maxScroll = Math.max(0, entries.size() - visibleRows);
        scroll = Math.min(scroll, maxScroll);

        context.drawTextWithShadow(textRenderer, "GEGENSTAND", x + 20, rowTop - 14, 0xFFFFD21C);
        context.drawTextWithShadow(textRenderer, "KAUFPREIS", x + panelWidth - 225, rowTop - 14, 0xFFFFD21C);
        context.drawTextWithShadow(textRenderer, "VERKAUF", x + panelWidth - 115, rowTop - 14, 0xFFFFD21C);

        for (int i = scroll; i < Math.min(entries.size(), scroll + visibleRows); i++) {
            AuctionHouseTracker.Listing listing = entries.get(i);
            int rowY = rowTop + (i - scroll) * rowHeight;
            if ((i - scroll) % 2 == 0) {
                context.fill(x + 12, rowY - 3, x + panelWidth - 12, rowY + 13, 0xFF1A1E27);
            }
            String item = textRenderer.trimToWidth(listing.itemName(), panelWidth - 360);
            context.drawTextWithShadow(textRenderer, item + " x" + listing.amount(), x + 20, rowY, 0xFFF0F2F5);

            String buy = listing.buyPrice() == null ? "—" : formatPrice(listing.buyPrice(), listing.currency());
            String sell = listing.sellPrice() == null ? "—" : formatPrice(listing.sellPrice(), listing.currency());
            context.drawTextWithShadow(textRenderer, buy, x + panelWidth - 225, rowY, 0xFFE9E9E9);
            context.drawTextWithShadow(textRenderer, sell, x + panelWidth - 115, rowY, 0xFFB7D99B);
        }

        if (entries.isEmpty()) {
            context.drawTextWithShadow(textRenderer,
                    "AH-Fenster oeffnen und Preis-Helper aktivieren. Preise muessen im Item-Text stehen.",
                    x + 20, rowTop + 12, 0xFFADB4C0);
        }

        context.drawTextWithShadow(textRenderer, "Mausrad: scrollen     ESC: zurueck",
                x + 20, y + panelHeight - 22, 0xFF818A99);
    }

    private static String formatPrice(double price, String currency) {
        return String.format(Locale.ROOT, "%,.0f %s", price, currency);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int panelHeight = Math.min(500, height - 32);
        int visibleRows = Math.max(1, (panelHeight - 108) / 17);
        int maxScroll = Math.max(0, AuctionHouseTracker.listings().size() - visibleRows);
        scroll = Math.max(0, Math.min(maxScroll, scroll + (verticalAmount < 0 ? 1 : -1)));
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
