package dev.acauction.currency;
import dev.acauction.AuctionPlugin;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import ru.riann369.smp.EconomySMPAPI;

/** AcAuction compatibility facade backed exclusively by the unified SMP wallet. */
public final class CurrencyManager {
    private final AuctionPlugin plugin;
    public CurrencyManager(AuctionPlugin plugin, Map<CurrencyType, Map<UUID, Double>> loaded) {
        this.plugin = plugin;
        Map<UUID, Double> legacy = loaded == null ? Map.of() : loaded.getOrDefault(CurrencyType.MONEY, Map.of());
        for (var entry : legacy.entrySet()) {
            UUID id = entry.getKey(); Double amount = entry.getValue();
            if (id == null || amount == null || !Double.isFinite(amount) || amount <= 0) continue;
            boolean ok = EconomySMPAPI.depositCashOnce(Bukkit.getOfflinePlayer(id), amount,
                "AcAuction legacy wallet import", "acauction-wallet-import:" + id);
            if (!ok) plugin.getLogger().severe("Legacy AcAuction balance import failed for " + id);
        }
    }
    public void reload() {}
    public boolean available(CurrencyType type) { return type == CurrencyType.MONEY && plugin.getConfig().getBoolean("currencies.money.enabled", true) && EconomySMPAPI.get() != null; }
    public double balance(CurrencyType type, OfflinePlayer player) { return type == CurrencyType.MONEY && EconomySMPAPI.get() != null ? EconomySMPAPI.cash(player) : 0; }
    public double round(CurrencyType type, double value) { return Math.round(value * 100.0) / 100.0; }
    public String format(CurrencyType type, double value) { return String.format(java.util.Locale.US, "%.2f%s", value, plugin.getConfig().getString("settings.currency-symbol", "₽")); }
    public String name(CurrencyType type) { return type == CurrencyType.MONEY ? "MONEY" : "DISABLED"; }
    public boolean withdraw(CurrencyType type, OfflinePlayer player, double amount) { return available(type) && Double.isFinite(amount) && amount > 0 && EconomySMPAPI.withdraw(player, amount, "Auction purchase"); }
    public boolean deposit(CurrencyType type, OfflinePlayer player, double amount) { return available(type) && Double.isFinite(amount) && amount > 0 && EconomySMPAPI.deposit(player, amount, "Auction payout"); }
    public boolean hasBalance(UUID id) { return true; }
    public double balance(UUID id) { return balance(CurrencyType.MONEY, Bukkit.getOfflinePlayer(id)); }
    public boolean withdraw(UUID id, double amount) { return withdraw(CurrencyType.MONEY, Bukkit.getOfflinePlayer(id), amount); }
    public void deposit(UUID id, double amount) { deposit(CurrencyType.MONEY, Bukkit.getOfflinePlayer(id), amount); }
}
