/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.Material
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.configuration.file.FileConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.ItemFlag
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.inventory.meta.SkullMeta
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.auction.Category;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.model.Listing;
import dev.acauction.model.StoredItem;
import dev.acauction.text.Messages;
import dev.acauction.text.TextFormatter;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class Gui {
    private Gui() {
    }

    public static ItemStack filler(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName((Component)Component.space());
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack button(AuctionPlugin plugin, String key, Material material, Object ... pairs) {
        return Gui.button(plugin, key, material, List.of(), pairs);
    }

    public static ItemStack button(AuctionPlugin plugin, String key, Material material, List<Component> extra, Object ... pairs) {
        String base = "gui.buttons." + key;
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(TextFormatter.parse(Messages.fill(plugin.getConfig().getString(base + ".name", key), pairs)));
        ArrayList<Component> lore = new ArrayList<Component>(plugin.messages().lines(base + ".lore", pairs));
        lore.addAll(extra);
        if (!lore.isEmpty()) {
            meta.lore(lore);
        }
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack head(AuctionPlugin plugin, Player owner, String key, Object ... pairs) {
        ItemStack stack = Gui.button(plugin, key, Material.PLAYER_HEAD, pairs);
        ItemMeta itemMeta = stack.getItemMeta();
        if (itemMeta instanceof SkullMeta) {
            SkullMeta skull = (SkullMeta)itemMeta;
            skull.setOwningPlayer((OfflinePlayer)owner);
            stack.setItemMeta((ItemMeta)skull);
        }
        return stack;
    }

    public static void glow(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        meta.setEnchantmentGlintOverride(Boolean.valueOf(true));
        stack.setItemMeta(meta);
    }

    public static void storageButton(AuctionPlugin plugin, Player player, Inventory inventory, int slot) {
        inventory.setItem(slot, Gui.button(plugin, "storage", Material.ENDER_CHEST, "count", "\u2026"));
        plugin.service().storageCount(player.getUniqueId()).thenAccept(count -> plugin.sync(() -> {
            ItemStack stack = Gui.button(plugin, "storage", Material.ENDER_CHEST, "count", count);
            if (count > 0) {
                Gui.glow(stack);
            }
            inventory.setItem(slot, stack);
        }));
    }

    public static ItemStack lotItem(AuctionPlugin plugin, Player viewer, Listing lot) {
        String unit;
        CurrencyManager cm = plugin.currencies();
        FileConfiguration cfg = plugin.getConfig();
        ItemStack stack = lot.item().clone();
        ItemMeta meta = stack.getItemMeta();
        ArrayList<Object> lore = meta.lore() == null ? new ArrayList<Object>() : new ArrayList(meta.lore());
        String price = cm.format(lot.currency(), lot.price());
        int amount = stack.getAmount();
        String string = unit = amount > 1 ? Messages.fill(cfg.getString("gui.unit-price", "<dark_gray>\u0426\u0435\u043d\u0430 \u0437\u0430 \u0448\u0442\u0443\u043a\u0443: <yellow>{price}"), "price", cm.format(lot.currency(), lot.price() / (double)amount)) : "";
        String hint = lot.seller().equals(viewer.getUniqueId()) ? cfg.getString("gui.hint-cancel", "<yellow>\u27a4 \u041f\u041a\u041c \u2014 \u0441\u043d\u044f\u0442\u044c \u0441\u043e\u0431\u0441\u0442\u0432\u0435\u043d\u043d\u044b\u0439 \u043b\u043e\u0442") : (cm.balance(lot.currency(), (OfflinePlayer)viewer) >= lot.price() ? cfg.getString("gui.hint-buy", "<green>\u27a4 \u041b\u041a\u041c \u2014 \u043a\u0443\u043f\u0438\u0442\u044c \u043f\u0440\u0435\u0434\u043c\u0435\u0442") : cfg.getString("gui.hint-poor", "<red>\u27a4 \u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u0441\u0440\u0435\u0434\u0441\u0442\u0432 \u0434\u043b\u044f \u043f\u043e\u043a\u0443\u043f\u043a\u0438"));
        String category = cfg.getString("gui.categories." + lot.category().name(), Gui.defaultCategory(lot.category()));
        List<String> tooltip = cfg.getStringList("gui.lot-lore");
        if (tooltip.isEmpty()) {
            tooltip = Gui.defaultLotLore();
        }
        lore.add(Component.empty());
        for (String raw : tooltip) {
            if (raw.equals("{unit}") && unit.isEmpty()) continue;
            if (raw.isEmpty()) {
                lore.add(Component.empty());
                continue;
            }
            lore.add(TextFormatter.parse(Messages.fill(raw, "seller", TextFormatter.sanitize(lot.sellerName()), "category", category, "currency", cm.name(lot.currency()), "price", price, "unit", unit, "time", Gui.timeLeft(lot.expires() - System.currentTimeMillis()), "hint", hint)));
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    private static List<String> defaultLotLore() {
        return List.of("<dark_gray>\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500 <aqua>\u0418\u041d\u0424\u041e\u0420\u041c\u0410\u0426\u0418\u042f \u041e \u041b\u041e\u0422\u0415 <dark_gray>\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500", "<gray>\u041f\u0440\u043e\u0434\u0430\u0432\u0435\u0446: <white>{seller}", "<gray>\u041a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u044f: <aqua>{category}", "<gray>\u0414\u043e \u043a\u043e\u043d\u0446\u0430: <yellow>{time}", "{unit}", "", "<gray>\u0421\u0442\u043e\u0438\u043c\u043e\u0441\u0442\u044c: <gold><bold>{price}", "", "{hint}");
    }

    private static String defaultCategory(Category category) {
        return switch (category) {
            default -> throw new MatchException(null, null);
            case Category.ALL -> "\u0412\u0441\u0435 \u043f\u0440\u0435\u0434\u043c\u0435\u0442\u044b";
            case Category.BLOCKS -> "\u0411\u043b\u043e\u043a\u0438";
            case Category.WEAPONS -> "\u041e\u0440\u0443\u0436\u0438\u0435";
            case Category.ARMOR -> "\u0411\u0440\u043e\u043d\u044f";
            case Category.TOOLS -> "\u0418\u043d\u0441\u0442\u0440\u0443\u043c\u0435\u043d\u0442\u044b";
            case Category.FOOD -> "\u0415\u0434\u0430";
            case Category.EGGS_SPAWNERS -> "\u042f\u0439\u0446\u0430 \u0438 \u0441\u043f\u0430\u0432\u043d\u0435\u0440\u044b";
            case Category.OTHER -> "\u0420\u0430\u0437\u043d\u043e\u0435";
        };
    }

    private static String timeLeft(long millis) {
        long minutes = Math.max(0L, millis / 60000L);
        long days = minutes / 1440L;
        long hours = minutes % 1440L / 60L;
        long restMinutes = minutes % 60L;
        if (minutes == 0L) {
            return "\u043c\u0435\u043d\u044c\u0448\u0435 \u043c\u0438\u043d\u0443\u0442\u044b";
        }
        StringBuilder out = new StringBuilder();
        if (days > 0L) {
            out.append(days).append("\u0434 ");
        }
        if (hours > 0L) {
            out.append(hours).append("\u0447 ");
        }
        if (restMinutes > 0L || out.length() == 0) {
            out.append(restMinutes).append("\u043c");
        }
        return out.toString().trim();
    }

    public static ItemStack storedItem(AuctionPlugin plugin, StoredItem stored) {
        ItemStack stack = stored.item();
        ItemMeta meta = stack.getItemMeta();
        ArrayList<Object> lore = meta.lore() == null ? new ArrayList<Object>() : new ArrayList(meta.lore());
        lore.add(Component.empty());
        lore.add(TextFormatter.parse(plugin.getConfig().getString("gui.hint-claim", "&a\u041d\u0430\u0436\u043c\u0438\u0442\u0435, \u0447\u0442\u043e\u0431\u044b \u0437\u0430\u0431\u0440\u0430\u0442\u044c")));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }
}

