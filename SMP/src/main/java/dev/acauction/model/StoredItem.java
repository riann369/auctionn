/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.inventory.ItemStack
 */
package dev.acauction.model;

import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public record StoredItem(long id, UUID owner, ItemStack item, long created) {
}

