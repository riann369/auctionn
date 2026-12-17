package ru.clans.economy;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * EconomySMP adapter. Reflection keeps Clans buildable without bundling the
 * economy plugin API. EconomySMP remains the single source of truth.
 */
public final class AcAuctionEconomy {
    private final Plugin economyPlugin;
    private final Class<?> api;
    private final Method cash;
    private final Method deposit;
    private final Method withdraw;

    public AcAuctionEconomy() {
        economyPlugin = Bukkit.getPluginManager().getPlugin("EconomySMP");
        Class<?> loadedApi = null;
        Method loadedCash = null, loadedDeposit = null, loadedWithdraw = null;
        if (economyPlugin != null && economyPlugin.isEnabled()) {
            try {
                loadedApi = Class.forName(
                    "ru.riann369.economysmp.EconomySMPAPI",
                    true,
                    economyPlugin.getClass().getClassLoader()
                );
                loadedCash = loadedApi.getMethod("cash", OfflinePlayer.class);
                loadedDeposit = loadedApi.getMethod("deposit", OfflinePlayer.class, double.class, String.class);
                loadedWithdraw = loadedApi.getMethod("withdraw", OfflinePlayer.class, double.class, String.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                loadedApi = null;
                loadedCash = null;
                loadedDeposit = null;
                loadedWithdraw = null;
            }
        }
        api = loadedApi;
        cash = loadedCash;
        deposit = loadedDeposit;
        withdraw = loadedWithdraw;
    }

    public boolean available() {
        return economyPlugin != null && economyPlugin.isEnabled()
            && api != null && cash != null && deposit != null && withdraw != null;
    }

    public String status() {
        return available()
            ? "EconomySMP подключён; Clans использует единый денежный баланс"
            : "EconomySMP не найден или его API несовместим; денежные операции Clans отключены";
    }

    public double balance(Player player) throws Exception {
        ensureAvailable();
        Object value = cash.invoke(null, (OfflinePlayer) player);
        if (value instanceof Number number) return number.doubleValue();
        throw new IllegalStateException("EconomySMP API не вернул баланс");
    }

    public boolean withdraw(Player player, double amount) throws Exception {
        ensureAvailable();
        Object result = withdraw.invoke(null, (OfflinePlayer) player, amount, "Clans transaction");
        return result instanceof Boolean value && value;
    }

    public void deposit(Player player, double amount) throws Exception {
        ensureAvailable();
        Object result = deposit.invoke(null, (OfflinePlayer) player, amount, "Clans transaction");
        if (!(result instanceof Boolean value) || !value) {
            throw new IllegalStateException("EconomySMP отклонил начисление");
        }
    }

    private void ensureAvailable() {
        if (!available()) throw new IllegalStateException(status());
    }
}
