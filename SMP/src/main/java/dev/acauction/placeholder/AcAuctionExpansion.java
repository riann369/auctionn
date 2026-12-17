/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  me.clip.placeholderapi.expansion.PlaceholderExpansion
 *  org.bukkit.OfflinePlayer
 *  org.jetbrains.annotations.NotNull
 */
package dev.acauction.placeholder;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyType;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

public final class AcAuctionExpansion
extends PlaceholderExpansion {
    private final AuctionPlugin plugin;

    public AcAuctionExpansion(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    @NotNull
    public String getIdentifier() {
        return "acauction";
    }

    @NotNull
    public String getAuthor() {
        return "AcAuction";
    }

    @NotNull
    public String getVersion() {
        return this.plugin.getDescription().getVersion();
    }

    public boolean persist() {
        return true;
    }

    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null || player.getUniqueId() == null) {
            return "0";
        }
        double balance = this.plugin.currencies().balance(CurrencyType.MONEY, player);
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "balance", "balance_formatted", "money" -> this.plugin.currencies().format(CurrencyType.MONEY, balance);
            case "balance_raw", "balance_number" -> AcAuctionExpansion.raw(balance);
            case "balance_compact" -> AcAuctionExpansion.compact(balance);
            default -> null;
        };
    }

    private static String raw(double value) {
        if (!Double.isFinite(value)) {
            return "0";
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static String compact(double value) {
        if (!Double.isFinite(value)) {
            return "0";
        }
        DecimalFormat format = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
        format.setGroupingUsed(true);
        return format.format(value);
    }
}

