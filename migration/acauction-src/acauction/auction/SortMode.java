/*
 * Decompiled with CFR 0.152.
 */
package dev.acauction.auction;

import dev.acauction.model.Listing;
import java.util.Comparator;

public enum SortMode {
    NEWEST,
    OLDEST,
    PRICE_LOW,
    PRICE_HIGH;

    public final Comparator<Listing> comparator = switch (this.ordinal()) {
        case 1 -> Comparator.comparingLong(Listing::created);
        case 2 -> Comparator.comparingDouble(Listing::price);
        case 3 -> Comparator.comparingDouble(Listing::price).reversed();
        default -> Comparator.comparingLong(Listing::created).reversed();
    };
}

