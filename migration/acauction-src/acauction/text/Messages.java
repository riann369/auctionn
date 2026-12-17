/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.Location
 *  org.bukkit.Sound
 *  org.bukkit.command.CommandSender
 *  org.bukkit.entity.Player
 */
package dev.acauction.text;

import dev.acauction.AuctionPlugin;
import dev.acauction.text.TextFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Messages {
    private final AuctionPlugin plugin;

    public Messages(AuctionPlugin p) {
        this.plugin = p;
    }

    public static String fill(String s, Object ... pairs) {
        String out = s == null ? "" : s;
        int i = 0;
        while (i + 1 < pairs.length) {
            out = out.replace("{" + String.valueOf(pairs[i]) + "}", String.valueOf(pairs[i + 1]));
            i += 2;
        }
        return out;
    }

    public List<String> lines(String key) {
        return this.plugin.getConfig().getStringList("messages." + key);
    }

    public List<Component> lines(String path, Object ... pairs) {
        ArrayList<Component> result = new ArrayList<Component>();
        for (String line : this.plugin.getConfig().getStringList(path)) {
            result.add(TextFormatter.parse(Messages.fill(line, pairs)));
        }
        return result;
    }

    public static String time(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        long days = totalSeconds / 86400L;
        long hours = totalSeconds % 86400L / 3600L;
        long minutes = totalSeconds % 3600L / 60L;
        long seconds = totalSeconds % 60L;
        String clock = String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds);
        return days > 0L ? days + "\u0434 " + clock : clock;
    }

    public void send(CommandSender sender, String key, Object ... pairs) {
        String raw = this.plugin.getConfig().getString("messages." + key, this.defaultMessage(key));
        String prefix = this.plugin.getConfig().getString("messages.prefix", "<gradient:#36D1DC:#5B86E5>AcAuction</gradient> <dark_gray>\u00bb</dark_gray> ");
        sender.sendMessage(TextFormatter.parse(prefix + Messages.fill(raw, pairs)));
    }

    public void actionBar(Player p, String key, Object ... pairs) {
        p.sendActionBar(TextFormatter.parse(Messages.fill(this.plugin.getConfig().getString("messages." + key, key), pairs)));
    }

    public void sound(Player p, String key) {
        try {
            Location location = p.getLocation();
            p.playSound(location, switch (key) {
                case "success", "sold" -> Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
                case "error" -> Sound.ENTITY_VILLAGER_NO;
                default -> Sound.UI_BUTTON_CLICK;
            }, 1.0f, 1.0f);
        }
        catch (Exception exception) {
            // empty catch block
        }
    }

    private String defaultMessage(String k) {
        return switch (k) {
            case "players-only" -> "\u0422\u043e\u043b\u044c\u043a\u043e \u0438\u0433\u0440\u043e\u043a \u043c\u043e\u0436\u0435\u0442 \u0432\u044b\u043f\u043e\u043b\u043d\u0438\u0442\u044c \u044d\u0442\u0443 \u043a\u043e\u043c\u0430\u043d\u0434\u0443.";
            case "no-permission" -> "\u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u043f\u0440\u0430\u0432.";
            case "hold-item" -> "\u0412\u043e\u0437\u044c\u043c\u0438 \u043f\u0440\u0435\u0434\u043c\u0435\u0442 \u0432 \u0440\u0443\u043a\u0443.";
            case "creative" -> "\u041f\u0440\u043e\u0434\u0430\u0436\u0430 \u0432 Creative \u0437\u0430\u043f\u0440\u0435\u0449\u0435\u043d\u0430.";
            case "blocked-item" -> "\u042d\u0442\u043e\u0442 \u043f\u0440\u0435\u0434\u043c\u0435\u0442 \u0437\u0430\u043f\u0440\u0435\u0449\u0451\u043d.";
            case "currency-unavailable" -> "\u0412\u0430\u043b\u044e\u0442\u0430 \u043e\u0442\u043a\u043b\u044e\u0447\u0435\u043d\u0430.";
            case "bad-price" -> "\u0426\u0435\u043d\u0430 \u0434\u043e\u043b\u0436\u043d\u0430 \u0431\u044b\u0442\u044c \u043e\u0442 {min} \u0434\u043e {max}.";
            case "limit" -> "\u0414\u043e\u0441\u0442\u0438\u0433\u043d\u0443\u0442 \u043b\u0438\u043c\u0438\u0442 \u043b\u043e\u0442\u043e\u0432: {limit}.";
            case "error" -> "\u041f\u0440\u043e\u0438\u0437\u043e\u0448\u043b\u0430 \u043e\u0448\u0438\u0431\u043a\u0430.";
            case "listed" -> "\u041b\u043e\u0442 #{id} \u0432\u044b\u0441\u0442\u0430\u0432\u043b\u0435\u043d: {item} x{amount}, \u0446\u0435\u043d\u0430 {price}.";
            case "gone" -> "\u041b\u043e\u0442 \u0443\u0436\u0435 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d.";
            case "own-lot" -> "\u041d\u0435\u043b\u044c\u0437\u044f \u043a\u0443\u043f\u0438\u0442\u044c \u0441\u043e\u0431\u0441\u0442\u0432\u0435\u043d\u043d\u044b\u0439 \u043b\u043e\u0442.";
            case "not-enough" -> "\u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u0434\u0435\u043d\u0435\u0433.";
            case "inventory-full" -> "\u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u043c\u0435\u0441\u0442\u0430 \u0432 \u0438\u043d\u0432\u0435\u043d\u0442\u0430\u0440\u0435.";
            case "bought" -> "\u041f\u043e\u043a\u0443\u043f\u043a\u0430: {item} x{amount} \u0437\u0430 {price}.";
            case "sold" -> "\u0422\u0432\u043e\u0439 \u043b\u043e\u0442 \u043a\u0443\u043f\u0438\u043b {buyer}: {item}, \u0434\u043e\u0445\u043e\u0434 {income}.";
            case "cancelled" -> "\u041b\u043e\u0442 \u0441\u043d\u044f\u0442.";
            case "expired" -> "\u0421\u0440\u043e\u043a \u043b\u043e\u0442\u0430 \u0438\u0441\u0442\u0451\u043a, \u043f\u0440\u0435\u0434\u043c\u0435\u0442 \u043e\u0442\u043f\u0440\u0430\u0432\u043b\u0435\u043d \u0432 \u0445\u0440\u0430\u043d\u0438\u043b\u0438\u0449\u0435.";
            case "admin-not-found" -> "\u041d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d\u043e.";
            case "admin-done" -> "\u0413\u043e\u0442\u043e\u0432\u043e: {count}.";
            case "offline-summary" -> "\u041f\u043e\u043a\u0430 \u0442\u0435\u0431\u044f \u043d\u0435 \u0431\u044b\u043b\u043e, \u043f\u0440\u043e\u0434\u0430\u043d\u043e \u043b\u043e\u0442\u043e\u0432: {count}.";
            case "offline-line" -> "{item}: {income}.";
            case "storage-reminder" -> "\u0412 \u0445\u0440\u0430\u043d\u0438\u043b\u0438\u0449\u0435 \u043f\u0440\u0435\u0434\u043c\u0435\u0442\u043e\u0432: {count}.";
            case "reloaded" -> "\u041a\u043e\u043d\u0444\u0438\u0433\u0443\u0440\u0430\u0446\u0438\u044f \u043f\u0435\u0440\u0435\u0437\u0430\u0433\u0440\u0443\u0436\u0435\u043d\u0430.";
            case "usage" -> "\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /ac [sell <price>]";
            case "usage-admin" -> "\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /ac admin ...";
            case "bad-currency" -> "\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u0430\u044f \u0432\u0430\u043b\u044e\u0442\u0430.";
            case "balance" -> "\u0411\u0430\u043b\u0430\u043d\u0441: {money}.";
            case "balance-changed" -> "\u0411\u0430\u043b\u0430\u043d\u0441 \u0438\u0433\u0440\u043e\u043a\u0430 {player} \u0438\u0437\u043c\u0435\u043d\u0451\u043d.";
            case "smp-spawn-usage" -> "\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /smpspawnset \u2014 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u044c SMP-\u0442\u043e\u0447\u043a\u0443 \u0432 \u0442\u0435\u043a\u0443\u0449\u0435\u043c \u043c\u0438\u0440\u0435.";
            case "smp-spawn-set" -> "<green>\u0422\u043e\u0447\u043a\u0430 \u0432\u043e\u0437\u0440\u043e\u0436\u0434\u0435\u043d\u0438\u044f SMP \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u043b\u0435\u043d\u0430: <white>{world} <gray>({x}, {y}, {z})<green>. \u0422\u0435\u043b\u0435\u043f\u043e\u0440\u0442\u0430\u0446\u0438\u044f \u043f\u043e\u0441\u043b\u0435 \u0441\u043c\u0435\u0440\u0442\u0438 \u0431\u0443\u0434\u0435\u0442 \u0440\u0430\u0431\u043e\u0442\u0430\u0442\u044c \u0442\u043e\u043b\u044c\u043a\u043e \u0432 \u044d\u0442\u043e\u043c \u043c\u0438\u0440\u0435.";
            case "donate-blocked" -> "\u042d\u0442\u043e\u0442 \u043f\u0440\u0435\u0434\u043c\u0435\u0442 \u043d\u0435\u043b\u044c\u0437\u044f \u043f\u0440\u043e\u0434\u0430\u0432\u0430\u0442\u044c \u0437\u0430 \u044d\u0442\u0443 \u0432\u0430\u043b\u044e\u0442\u0443.";
            case "storage-empty" -> "\u0425\u0440\u0430\u043d\u0438\u043b\u0438\u0449\u0435 \u043f\u0443\u0441\u0442\u043e.";
            default -> k;
        };
    }
}

