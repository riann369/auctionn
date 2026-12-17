/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.OfflinePlayer
 */
package dev.acauction.currency;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyType;
import dev.acauction.storage.Database;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

public final class CurrencyManager {
    private final AuctionPlugin plugin;
    private final Map<CurrencyType, Map<UUID, Double>> balances;

    public CurrencyManager(AuctionPlugin p, Map<CurrencyType, Map<UUID, Double>> loaded) {
        this.plugin = p;
        this.balances = new EnumMap<CurrencyType, Map<UUID, Double>>(CurrencyType.class);
        for (CurrencyType t : CurrencyType.values()) {
            this.balances.put(t, new ConcurrentHashMap());
        }
        this.balances.putAll(loaded);
    }

    public void reload() {
    }

    public boolean available(CurrencyType t) {
        return t == CurrencyType.MONEY && this.plugin.getConfig().getBoolean("currencies.money.enabled", true);
    }

    public double balance(CurrencyType t, OfflinePlayer p) {
        return this.balances.get((Object)t).getOrDefault(p.getUniqueId(), 0.0);
    }

    public double round(CurrencyType t, double v) {
        return (double)Math.round(v * 100.0) / 100.0;
    }

    public String format(CurrencyType t, double v) {
        return String.format(Locale.US, "%.2f%s", v, this.plugin.getConfig().getString("settings.currency-symbol", "$"));
    }

    public String name(CurrencyType t) {
        return t == CurrencyType.MONEY ? "MONEY" : "DISABLED";
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    public boolean withdraw(CurrencyType t, OfflinePlayer p, double amount) {
        if (!this.available(t) || !Double.isFinite(amount) || amount <= 0.0) {
            return false;
        }
        UUID id = p.getUniqueId();
        Map<UUID, Double> map = this.balances.get((Object)t);
        synchronized (map) {
            double old = this.balance(t, p);
            if (old + 1.0E-8 < amount) {
                return false;
            }
            this.set(t, id, this.round(t, old - amount));
            return true;
        }
    }

    public boolean deposit(CurrencyType t, OfflinePlayer p, double amount) {
        if (!this.available(t) || !Double.isFinite(amount) || amount <= 0.0) {
            return false;
        }
        this.set(t, p.getUniqueId(), this.round(t, this.balance(t, p) + amount));
        return true;
    }

    private void set(CurrencyType t, UUID id, double amount) {
        this.balances.get((Object)t).put(id, amount);
        this.plugin.database().submit(c -> {
            Database.update(c, "INSERT INTO ac_balances(player,currency,amount) VALUES(?,?,?) ON CONFLICT(player,currency) DO UPDATE SET amount=excluded.amount", id.toString(), t.name(), amount);
            return null;
        });
    }

    public boolean hasBalance(UUID id) {
        return this.balances.get((Object)CurrencyType.MONEY).containsKey(id);
    }

    public double balance(UUID id) {
        return this.balances.get((Object)CurrencyType.MONEY).getOrDefault(id, 0.0);
    }

    public boolean withdraw(UUID id, double amount) {
        return this.withdraw(CurrencyType.MONEY, Bukkit.getOfflinePlayer((UUID)id), amount);
    }

    public void deposit(UUID id, double amount) {
        this.deposit(CurrencyType.MONEY, Bukkit.getOfflinePlayer((UUID)id), amount);
    }
}

