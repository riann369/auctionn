/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.entity.Player
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 */
package dev.acauction.auction;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class Items {
    private Items() {
    }

    public static byte[] bytes(ItemStack item) {
        return item.serializeAsBytes();
    }

    public static ItemStack read(byte[] data) {
        return ItemStack.deserializeBytes((byte[])data);
    }

    public static String pretty(Material material) {
        StringBuilder out = new StringBuilder();
        for (String part : material.name().toLowerCase(Locale.ROOT).split("_")) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    public static String name(ItemStack item) {
        String plain;
        Component component;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName() && (component = meta.displayName()) != null && !(plain = PlainTextComponentSerializer.plainText().serialize(component).trim()).isEmpty()) {
            return plain;
        }
        return Items.pretty(item.getType());
    }

    public static String searchText(ItemStack item) {
        return (Items.name(item) + " " + Items.pretty(item.getType()) + " " + item.getType().name().replace('_', ' ')).toLowerCase(Locale.ROOT);
    }

    private static Inventory simulate(Player player) {
        Inventory simulation = Bukkit.createInventory(null, (int)36);
        ItemStack[] contents = player.getInventory().getStorageContents();
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; ++i) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        simulation.setContents(copy);
        return simulation;
    }

    public static boolean canFit(Player player, List<ItemStack> items) {
        Inventory simulation = Items.simulate(player);
        for (ItemStack item : items) {
            if (simulation.addItem(new ItemStack[]{item.clone()}).isEmpty()) continue;
            return false;
        }
        return true;
    }

    public static List<Integer> fitting(Player player, List<ItemStack> items) {
        Inventory simulation = Items.simulate(player);
        ArrayList<Integer> result = new ArrayList<Integer>();
        for (int i = 0; i < items.size(); ++i) {
            if (!simulation.addItem(new ItemStack[]{items.get(i).clone()}).isEmpty()) continue;
            result.add(i);
        }
        return result;
    }
}

