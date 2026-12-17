/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.inventory.ItemStack
 */
package dev.acauction.model;

import dev.acauction.auction.Category;
import dev.acauction.currency.CurrencyType;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public record Listing(long id, UUID seller, String sellerName, ItemStack item, CurrencyType currency, double price, long created, long expires, String searchText, Category category) {
    public boolean expired() {
        return this.expires <= System.currentTimeMillis();
    }
}

