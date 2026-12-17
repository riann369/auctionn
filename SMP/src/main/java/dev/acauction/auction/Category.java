/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Material
 */
package dev.acauction.auction;

import org.bukkit.Material;

public enum Category {
    ALL,
    BLOCKS,
    WEAPONS,
    ARMOR,
    TOOLS,
    FOOD,
    EGGS_SPAWNERS,
    OTHER;


    public static Category of(Material material) {
        String name = material.name();
        if (name.contains("SPAWNER") || name.endsWith("_SPAWN_EGG")) {
            return EGGS_SPAWNERS;
        }
        if (material.isBlock()) {
            return BLOCKS;
        }
        if (name.endsWith("_SWORD") || name.endsWith("_AXE") || name.equals("BOW") || name.equals("CROSSBOW") || name.equals("TRIDENT") || name.equals("MACE")) {
            return WEAPONS;
        }
        if (name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")) {
            return ARMOR;
        }
        if (name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE")) {
            return TOOLS;
        }
        if (name.contains("FOOD") || name.contains("APPLE") || name.contains("BREAD") || name.contains("COOKED_") || name.equals("CARROT") || name.equals("POTATO")) {
            return FOOD;
        }
        return OTHER;
    }
}

