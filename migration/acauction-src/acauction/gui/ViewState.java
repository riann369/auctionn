/*
 * Decompiled with CFR 0.152.
 */
package dev.acauction.gui;

import dev.acauction.auction.Category;
import dev.acauction.auction.SortMode;
import dev.acauction.currency.CurrencyType;
import java.util.UUID;

public final class ViewState {
    public int page;
    public CurrencyType currency;
    public Category category = Category.ALL;
    public SortMode sort = SortMode.NEWEST;
    public String search = "";
    public UUID seller;
}

