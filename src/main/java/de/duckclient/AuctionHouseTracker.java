package de.duckclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads prices that are already visible in an open auction-house inventory.
 * It does not send requests, click listings, or invent missing sale prices.
 */
public final class AuctionHouseTracker {
    private static final Pattern NUMBER = Pattern.compile("(?i)([0-9][0-9.,]*(?:\\s*[kmb])?)");
    private static final Pattern PRICE_CONTEXT = Pattern.compile(
            "(?i)(price|preis|buy|kauf|sell|verkauf|sold|coins?|geld|cost|\\$|€)"
    );
    private static final Pattern SELL_CONTEXT = Pattern.compile(
            "(?i)(sell|verkauf|sold|verkauft|resell)"
    );

    public record Listing(String itemName, int amount, Double buyPrice, Double sellPrice, String currency, String sourceLine) {}

    private static List<Listing> listings = List.of();
    private static long lastReadTime;
    private static String status = "AH noch nicht gelesen";

    private AuctionHouseTracker() {}

    public static void tick(MinecraftClient client) {
        if (!ClientModules.isEnabled(ClientModules.Feature.AH_PRICE_HELPER)
                || client.player == null
                || !(client.currentScreen instanceof HandledScreen<?>)) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastReadTime < 350) return;
        lastReadTime = now;

        Map<String, Listing> found = new LinkedHashMap<>();
        for (ItemStack stack : client.player.currentScreenHandler.getStacks()) {
            if (stack == null || stack.isEmpty()) continue;
            LoreComponent lore = stack.get(DataComponentTypes.LORE);
            if (lore == null || lore.lines().isEmpty()) continue;

            Double buyPrice = null;
            Double sellPrice = null;
            String currency = "";
            String source = "";

            for (Text text : lore.lines()) {
                String line = text.getString();
                if (!PRICE_CONTEXT.matcher(line).find()) continue;

                Matcher matcher = NUMBER.matcher(line);
                if (!matcher.find()) continue;

                Double parsed = parseNumber(matcher.group(1));
                if (parsed == null || parsed <= 0) continue;

                if (currency.isEmpty()) {
                    if (line.contains("$")) currency = "$";
                    else if (line.contains("€")) currency = "€";
                    else if (line.toLowerCase(Locale.ROOT).contains("coin")) currency = "Coins";
                    else currency = "Server-Waehrung";
                }

                if (SELL_CONTEXT.matcher(line).find()) {
                    if (sellPrice == null) sellPrice = parsed;
                } else {
                    if (buyPrice == null) buyPrice = parsed;
                }
                source = line;
            }

            if (buyPrice != null || sellPrice != null) {
                String name = stack.getName().getString();
                String key = name + "|" + stack.getCount() + "|" + buyPrice + "|" + sellPrice;
                found.put(key, new Listing(name, stack.getCount(), buyPrice, sellPrice, currency, source));
            }
        }

        List<Listing> sorted = new ArrayList<>(found.values());
        sorted.sort(Comparator.comparingDouble(AuctionHouseTracker::sortPrice));
        listings = List.copyOf(sorted);
        status = listings.isEmpty()
                ? "Keine lesbaren Preisangaben gefunden. Das AH muss Preise in Lore/Text anzeigen."
                : listings.size() + " Angebote mit sichtbaren Preisen erfasst";
    }

    private static double sortPrice(Listing listing) {
        if (listing.buyPrice() != null) return listing.buyPrice();
        if (listing.sellPrice() != null) return listing.sellPrice();
        return Double.MAX_VALUE;
    }

    private static Double parseNumber(String raw) {
        String value = raw.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        double multiplier = 1.0;
        if (value.endsWith("k")) {
            multiplier = 1_000.0;
            value = value.substring(0, value.length() - 1);
        } else if (value.endsWith("m")) {
            multiplier = 1_000_000.0;
            value = value.substring(0, value.length() - 1);
        } else if (value.endsWith("b")) {
            multiplier = 1_000_000_000.0;
            value = value.substring(0, value.length() - 1);
        }

        int lastDot = value.lastIndexOf('.');
        int lastComma = value.lastIndexOf(',');
        if (lastDot >= 0 && lastComma >= 0) {
            if (lastDot > lastComma) value = value.replace(",", "");
            else value = value.replace(".", "").replace(',', '.');
        } else if (lastComma >= 0) {
            int decimals = value.length() - lastComma - 1;
            value = decimals == 3 ? value.replace(",", "") : value.replace(',', '.');
        } else if (lastDot >= 0) {
            int decimals = value.length() - lastDot - 1;
            if (decimals == 3) value = value.replace(".", "");
        }

        try {
            return Double.parseDouble(value) * multiplier;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static List<Listing> listings() {
        return listings;
    }

    public static String status() {
        return status;
    }
}
