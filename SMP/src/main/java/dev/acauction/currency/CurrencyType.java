/*
 * Decompiled with CFR 0.152.
 */
package dev.acauction.currency;

import java.util.Optional;

public enum CurrencyType {
    MONEY("money"),
    DONATE("donate");

    private final String key;

    private CurrencyType(String key) {
        this.key = key;
    }

    public String key() {
        return this.key;
    }

    public static Optional<CurrencyType> parse(String s) {
        if (s == null) {
            return Optional.empty();
        }
        for (CurrencyType t : CurrencyType.values()) {
            if (!t.key.equalsIgnoreCase(s)) continue;
            return Optional.of(t);
        }
        return Optional.empty();
    }
}

