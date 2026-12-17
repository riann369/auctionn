package dev.acauction.currency;

import dev.acauction.AuctionPlugin;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import ru.riann369.economysmp.EconomySMPAPI;

/**
 * Compatibility facade: AcAuction keeps its public call sites, but all money
 * operations are routed to EconomySMP. The legacy wallet is imported once.
 */
public final class CurrencyManager {
    private final AuctionPlugin plugin;

    public CurrencyManager(AuctionPlugin plugin, Map<CurrencyType, Map<UUID, Double>> loaded) {
        this.plugin = plugin;
        Map<UUID, Double> legacy = loaded == null
                ? Map.of()
                : loaded.getOrDefault(CurrencyType.MONEY, Map.of());

        int imported = 0;
        for (Map.Entry<UUID, Double> entry : legacy.entrySet()) {
            UUID playerId = entry.getKey();
            Double amount = entry.getValue();
            if (playerId == null || amount == null || !Double.isFinite(amount) || amount <= 0.0) {
                continue;
            }
            String operationId = "acauction-wallet-import:" + playerId;
            boolean ok = EconomySMPAPI.depositCashOnce(
                    Bukkit.getOfflinePlayer(playerId),
                    amount,
                    "AcAuction legacy wallet import",
                    operationId
            );
            if (ok) {
                imported++;
            } else {
                plugin.getLogger().severe("Не удалось перенести старый баланс AcAuction игрока "
                        + playerId + ". Старые данные сохранены в auction.db; импорт повторится при следующем запуске.");
            }
        }
        if (imported > 0) {
            plugin.getLogger().info("Перенесено старых AcAuction-балансов в EconomySMP: " + imported
                    + ". Импорт защищён от повторного начисления.");
        }
    }

    public void reload() {
        // EconomySMP owns the live account state and configuration.
    }

    public boolean available(CurrencyType type) {
        return type == CurrencyType.MONEY
                && plugin.getConfig().getBoolean("currencies.money.enabled", true)
                && EconomySMPAPI.get() != null;
    }

    public double balance(CurrencyType type, OfflinePlayer player) {
        if (type != CurrencyType.MONEY || player == null || EconomySMPAPI.get() == null) {
            return 0.0;
        }
        return EconomySMPAPI.cash(player);
    }

    public double round(CurrencyType type, double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public String format(CurrencyType type, double value) {
        String symbol = plugin.getConfig().getString("settings.currency-symbol", "₽");
        return String.format(java.util.Locale.US, "%.2f%s", value, symbol);
    }

    public String name(CurrencyType type) {
        return type == CurrencyType.MONEY ? "MONEY" : "DISABLED";
    }

    public boolean withdraw(CurrencyType type, OfflinePlayer player, double amount) {
        if (!available(type) || player == null || !Double.isFinite(amount) || amount <= 0.0) {
            return false;
        }
        return EconomySMPAPI.withdraw(player, amount, "AcAuction: auction or bounty debit");
    }

    public boolean deposit(CurrencyType type, OfflinePlayer player, double amount) {
        if (!available(type) || player == null || !Double.isFinite(amount) || amount <= 0.0) {
            return false;
        }
        return EconomySMPAPI.deposit(player, amount, "AcAuction: auction or bounty credit");
    }

    /**
     * AcAuction's join listener used this to grant its own starting-money.
     * Always return true: new accounts and starting cash are now managed by
     * EconomySMP, so AcAuction must never grant a second starting balance.
     */
    public boolean hasBalance(UUID playerId) {
        return true;
    }

    public double balance(UUID playerId) {
        return balance(CurrencyType.MONEY, Bukkit.getOfflinePlayer(playerId));
    }

    public boolean withdraw(UUID playerId, double amount) {
        return withdraw(CurrencyType.MONEY, Bukkit.getOfflinePlayer(playerId), amount);
    }

    public void deposit(UUID playerId, double amount) {
        deposit(CurrencyType.MONEY, Bukkit.getOfflinePlayer(playerId), amount);
    }
}
