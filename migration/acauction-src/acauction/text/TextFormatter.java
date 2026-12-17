/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.minimessage.MiniMessage
 */
package dev.acauction.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

public final class TextFormatter {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private TextFormatter() {
    }

    public static Component parse(String s) {
        return MM.deserialize((Object)(s == null ? "" : s));
    }

    public static String sanitize(String s) {
        if (s == null) {
            return "";
        }
        return s.replaceAll("[\\r\\n\\t]", " ").replaceAll("<[^>]*>", "");
    }
}

