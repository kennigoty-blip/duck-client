package de.duckclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DuckClickGui extends Screen {
    private static final int YELLOW = 0xFFFFD21C;
    private static final String[] CATEGORIES = {"Alle", "Visuals", "Movement", "World", "Utility", "Market", "Info"};

    private String selectedCategory = "Alle";
    private String searchText = "";
    private boolean searchFocused = false;
    private int scrollRow = 0;

    private record ModuleInfo(ClientModules.Feature feature, String category, String name, String description) {}

    private static final ModuleInfo[] MODULES = {
            new ModuleInfo(ClientModules.Feature.ESP, "Visuals", "Singleplayer ESP",
                    "Leuchtende Umrisse fuer Kreaturen - nur Singleplayer"),
            new ModuleInfo(ClientModules.Feature.LIGHT_ESP, "Visuals", "Light ESP",
                    "Findet Fackeln und andere Lichtquellen - nur Singleplayer"),
            new ModuleInfo(ClientModules.Feature.STORAGE_ESP, "Visuals", "Storage ESP",
                    "Markiert Container und Inventar-Bloecke rot - nur Singleplayer"),
            new ModuleInfo(ClientModules.Feature.WEATHER_CHANGER, "Visuals", "Weather Changer",
                    "Lokaler Regeneffekt, nur auf deinem Bildschirm"),
            new ModuleInfo(ClientModules.Feature.INVIS_PARTICLES, "Visuals", "Invis Particles",
                    "Partikel an unsichtbaren Spielern - nur Singleplayer"),
            new ModuleInfo(ClientModules.Feature.SUS_CHUNKS, "World", "Sus-Chunks",
                    "Markiert kuenstliche Baumaterialien und Infrastruktur blau - nur Singleplayer"),
            new ModuleInfo(ClientModules.Feature.HUD, "Visuals", "Clean HUD",
                    "Zeigt Koordinaten und aktuelle FPS"),
            new ModuleInfo(ClientModules.Feature.FLIGHT_ASSIST, "Movement", "Flight Assist",
                    "Aktiviert Flug nur mit vorhandener Flug-Erlaubnis"),
            new ModuleInfo(ClientModules.Feature.MACE_OPTIMIZER, "Info", "Mace Optimizer",
                    "Zeigt die aktuelle Fallhoehe mit gehaltener Mace"),
            new ModuleInfo(ClientModules.Feature.INVENTORY_TRACKER, "Utility", "Inventory Tracker",
                    "Meldet Aenderungen deiner Item-Mengen"),
            new ModuleInfo(ClientModules.Feature.WAYPOINT_MANAGER, "Utility", "Waypoint Manager",
                    "Zeigt die Entfernung zum letzten Wegpunkt im HUD"),
            new ModuleInfo(ClientModules.Feature.AH_PRICE_HELPER, "Market", "AH Price Helper",
                    "Sortiert Preise aus sichtbaren Auktionshaus-Angeboten")
    };

    public DuckClickGui() {
        super(Text.literal("DUCK CLIENT"));
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0xD9080A0E);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        int panelWidth = Math.min(780, Math.max(300, this.width - 24));
        int panelHeight = Math.min(470, Math.max(300, this.height - 24));
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;
        int contentX = panelX + 170;
        int contentWidth = panelWidth - 190;

        rounded(context, panelX, panelY, panelWidth, panelHeight, 15, 0xFF101218);
        rounded(context, panelX + 1, panelY + 1, panelWidth - 2, 48, 14, 0xFF171A22);
        context.fill(panelX + 1, panelY + 47, panelX + panelWidth - 1, panelY + 49, 0xFFFFD21C);

        rounded(context, panelX + 16, panelY + 13, 30, 25, 7, YELLOW);
        context.drawCenteredTextWithShadow(textRenderer, "D", panelX + 31, panelY + 20, 0xFF101218);
        context.drawTextWithShadow(textRenderer, "DUCK CLIENT", panelX + 56, panelY + 13, 0xFFFFD21C);
        context.drawTextWithShadow(textRenderer, "CLIENT MODS  /  1.21.11", panelX + 56, panelY + 27, 0xFF9BA1AD);

        context.drawTextWithShadow(textRenderer, "MODULES", contentX, panelY + 67, 0xFFF4F5F7);
        context.drawTextWithShadow(textRenderer, enabledCount() + " MODULES AKTIV", contentX, panelY + 82, 0xFF9BA1AD);

        int searchX = panelX + panelWidth - 198;
        int searchY = panelY + 63;
        rounded(context, searchX, searchY, 180, 25, 7, searchFocused ? 0xFF282B33 : 0xFF20232B);
        context.drawTextWithShadow(textRenderer,
                searchText.isEmpty() ? "Suchen..." : searchText,
                searchX + 9, searchY + 8, searchText.isEmpty() ? 0xFF9298A4 : 0xFFF4F5F7);
        if (searchFocused) {
            context.fill(searchX + 8 + textRenderer.getWidth(searchText), searchY + 7,
                    searchX + 9 + textRenderer.getWidth(searchText), searchY + 18, YELLOW);
        }

        // Sidebar
        rounded(context, panelX + 12, panelY + 62, 142, panelHeight - 108, 10, 0xFF14171E);
        context.drawTextWithShadow(textRenderer, "KATEGORIEN", panelX + 23, panelY + 77, 0xFF777F8D);
        for (int i = 0; i < CATEGORIES.length; i++) {
            int y = panelY + 96 + i * 36;
            boolean selected = selectedCategory.equals(CATEGORIES[i]);
            if (selected) {
                rounded(context, panelX + 19, y - 5, 128, 27, 7, 0xFF2A2515);
                rounded(context, panelX + 19, y - 5, 3, 27, 2, YELLOW);
            }
            context.drawTextWithShadow(textRenderer, CATEGORIES[i],
                    panelX + 30, y + 3, selected ? YELLOW : 0xFFB7BDC8);
        }

        context.drawTextWithShadow(textRenderer, "M  /  MENU", panelX + 22,
                panelY + panelHeight - 37, 0xFF777F8D);

        // Module cards
        List<ModuleInfo> filtered = filteredModules();
        int listTop = panelY + 110;
        int footerY = panelY + panelHeight - 49;
        int cardHeight = 72;
        int rowGap = 10;
        int columns = contentWidth >= 390 ? 2 : 1;
        int cardWidth = (contentWidth - (columns - 1) * 12) / columns;
        int availableRows = Math.max(1, (footerY - listTop - 8) / (cardHeight + rowGap));
        int maxScroll = Math.max(0, (int) Math.ceil(filtered.size() / (double) columns) - availableRows);
        scrollRow = Math.min(scrollRow, maxScroll);

        for (int index = 0; index < filtered.size(); index++) {
            int row = index / columns;
            int column = index % columns;
            if (row < scrollRow || row >= scrollRow + availableRows) continue;

            int x = contentX + column * (cardWidth + 12);
            int y = listTop + (row - scrollRow) * (cardHeight + rowGap);
            ModuleInfo info = filtered.get(index);
            boolean enabled = ClientModules.isEnabled(info.feature());

            rounded(context, x, y, cardWidth, cardHeight, 9, enabled ? 0xFF242319 : 0xFF1A1D25);
            if (enabled) {
                rounded(context, x, y + 10, 3, cardHeight - 20, 2, YELLOW);
            }

            context.drawTextWithShadow(textRenderer, info.name(), x + 12, y + 13,
                    enabled ? YELLOW : 0xFFF1F2F4);
            context.drawTextWithShadow(textRenderer, info.description(), x + 12, y + 31, 0xFF9DA4B0);

            int switchX = x + cardWidth - 45;
            int switchY = y + 12;
            rounded(context, switchX, switchY, 34, 17, 8, enabled ? 0xFFFFD21C : 0xFF3B404B);
            rounded(context, switchX + (enabled ? 18 : 2), switchY + 2, 13, 13, 6,
                    enabled ? 0xFF171A20 : 0xFFB8BEC8);
            context.drawTextWithShadow(textRenderer, enabled ? "ON" : "OFF",
                    switchX + 2, switchY + 22, 0xFF858D9A);
        }

        if (filtered.isEmpty()) {
            context.drawTextWithShadow(textRenderer, "Keine Module gefunden.", contentX + 8, listTop + 12, 0xFFB7BDC8);
        }

        // Quick actions
        int actionY = panelY + panelHeight - 36;
        String[] actions = {"Wegpunkt +", "Wegpunkt -", "AH oeffnen", "AH Preise"};
        int[] actionColors = {0xFF393018, 0xFF242832, 0xFF242832, 0xFF393018};
        for (int i = 0; i < actions.length; i++) {
            int buttonX = contentX + i * 118;
            rounded(context, buttonX, actionY - 5, 110, 25, 7, actionColors[i]);
            context.drawCenteredTextWithShadow(textRenderer, actions[i],
                    buttonX + 55, actionY + 3, i == 0 || i == 3 ? YELLOW : 0xFFD8DCE3);
        }

        context.drawTextWithShadow(textRenderer, "Wegpunkte: " + Waypoints.all().size(),
                panelX + panelWidth - 105, panelY + panelHeight - 26, 0xFF858D9A);
    }

    private List<ModuleInfo> filteredModules() {
        List<ModuleInfo> result = new ArrayList<>();
        String query = searchText.toLowerCase(Locale.ROOT);
        for (ModuleInfo info : MODULES) {
            boolean categoryMatches = selectedCategory.equals("Alle") || selectedCategory.equals(info.category());
            boolean searchMatches = query.isEmpty()
                    || info.name().toLowerCase(Locale.ROOT).contains(query)
                    || info.description().toLowerCase(Locale.ROOT).contains(query);
            if (categoryMatches && searchMatches) result.add(info);
        }
        return result;
    }

    private int enabledCount() {
        int count = 0;
        for (ModuleInfo info : MODULES) {
            if (ClientModules.isEnabled(info.feature())) count++;
        }
        return count;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.buttonInfo().button();
        if (button != GLFW.GLFW_MOUSE_BUTTON_1) return super.mouseClicked(click, doubled);

        int panelWidth = Math.min(780, Math.max(300, this.width - 24));
        int panelHeight = Math.min(470, Math.max(300, this.height - 24));
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;
        int contentX = panelX + 170;
        int contentWidth = panelWidth - 190;

        int searchX = panelX + panelWidth - 198;
        int searchY = panelY + 63;
        searchFocused = inside(mouseX, mouseY, searchX, searchY, 180, 25);

        for (int i = 0; i < CATEGORIES.length; i++) {
            int y = panelY + 91 + i * 36;
            if (inside(mouseX, mouseY, panelX + 17, y, 132, 30)) {
                selectedCategory = CATEGORIES[i];
                scrollRow = 0;
                searchFocused = false;
                return true;
            }
        }

        List<ModuleInfo> filtered = filteredModules();
        int listTop = panelY + 110;
        int footerY = panelY + panelHeight - 49;
        int cardHeight = 72;
        int rowGap = 10;
        int columns = contentWidth >= 390 ? 2 : 1;
        int cardWidth = (contentWidth - (columns - 1) * 12) / columns;
        int availableRows = Math.max(1, (footerY - listTop - 8) / (cardHeight + rowGap));
        int maxScroll = Math.max(0, (int) Math.ceil(filtered.size() / (double) columns) - availableRows);
        scrollRow = Math.min(scrollRow, maxScroll);

        for (int index = 0; index < filtered.size(); index++) {
            int row = index / columns;
            int column = index % columns;
            if (row < scrollRow || row >= scrollRow + availableRows) continue;
            int x = contentX + column * (cardWidth + 12);
            int y = listTop + (row - scrollRow) * (cardHeight + rowGap);
            if (inside(mouseX, mouseY, x, y, cardWidth, cardHeight)) {
                ClientModules.toggle(filtered.get(index).feature());
                return true;
            }
        }

        int actionY = panelY + panelHeight - 36;
        if (inside(mouseX, mouseY, contentX, actionY - 5, 110, 25)) {
            DuckClient.saveWaypoint();
            return true;
        }
        if (inside(mouseX, mouseY, contentX + 118, actionY - 5, 110, 25)) {
            Waypoints.removeLast();
            if (client != null && client.player != null) {
                client.player.sendMessage(Text.literal("§e[DUCK] §fLetzter Wegpunkt geloescht."), true);
            }
            return true;
        }
        if (inside(mouseX, mouseY, contentX + 236, actionY - 5, 110, 25)) {
            if (client != null && client.getNetworkHandler() != null) {
                client.getNetworkHandler().sendChatCommand("ah");
            }
            return true;
        }
        if (inside(mouseX, mouseY, contentX + 354, actionY - 5, 110, 25)) {
            if (ClientModules.isEnabled(ClientModules.Feature.AH_PRICE_HELPER)) {
                if (client != null) client.setScreen(new AuctionPriceScreen());
            } else if (client != null && client.player != null) {
                client.player.sendMessage(Text.literal("§e[DUCK] §fBitte zuerst AH Price Helper aktivieren."), true);
            }
            return true;
        }

        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int panelWidth = Math.min(780, Math.max(300, this.width - 24));
        int panelHeight = Math.min(470, Math.max(300, this.height - 24));
        int panelX = (this.width - panelWidth) / 2;
        int panelY = (this.height - panelHeight) / 2;
        if (inside(mouseX, mouseY, panelX + 160, panelY + 100, panelWidth - 174, panelHeight - 155)) {
            scrollRow = Math.max(0, scrollRow + (verticalAmount < 0 ? 1 : -1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean charTyped(CharInput input) {
        int codepoint = input.codepoint();
        if (searchFocused && !Character.isISOControl(codepoint)) {
            searchText += new String(Character.toChars(codepoint));
            scrollRow = 0;
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();
        if (searchFocused && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!searchText.isEmpty()) searchText = searchText.substring(0, searchText.length() - 1);
            scrollRow = 0;
            return true;
        }
        if (searchFocused && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            searchFocused = false;
            return true;
        }
        return super.keyPressed(input);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private static void rounded(DrawContext context, int x, int y, int width, int height, int radius, int color) {
        int r = Math.min(radius, Math.min(width, height) / 2);
        context.fill(x + r, y, x + width - r, y + height, color);
        context.fill(x, y + r, x + width, y + height - r, color);
        for (int i = 0; i < r; i++) {
            int inset = r - (int) Math.sqrt(r * r - (r - i) * (r - i));
            context.fill(x + inset, y + i, x + width - inset, y + i + 1, color);
            context.fill(x + inset, y + height - 1 - i, x + width - inset, y + height - i, color);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
