package ru.riann369.smp;

import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.ServicePriority;

import java.util.List;

/** Vault exposes one account only; UnifiedSMPPlugin deliberately maps it to cash, never bank. */
public final class VaultEconomy extends AbstractEconomy {
    private final UnifiedSMPPlugin plugin;
    public VaultEconomy(UnifiedSMPPlugin plugin) { this.plugin = plugin; }
    @Override public boolean isEnabled() { return plugin.isEnabled(); }
    @Override public String getName() { return "EconomySMP"; }
    @Override public boolean hasBankSupport() { return false; }
    @Override public int fractionalDigits() { return 2; }
    @Override public String format(double amount) { return String.format(java.util.Locale.US, "%,.2f %s", amount, plugin.getConfig().getString("settings.currency-symbol", "⛃")); }
    @Override public String currencyNamePlural() { return plugin.getConfig().getString("settings.currency-name", "монет"); }
    @Override public String currencyNameSingular() { return plugin.getConfig().getString("settings.currency-name", "монета"); }
    @Override public boolean hasAccount(OfflinePlayer player) { return true; }
    @Override public boolean hasAccount(String playerName) { return getBalance(playerName) >= 0; }
    @Override public boolean hasAccount(OfflinePlayer player, String worldName) { return hasAccount(player); }
    @Override public boolean hasAccount(String playerName, String worldName) { return hasAccount(playerName); }
    @Override public double getBalance(OfflinePlayer player) { return plugin.getCash(player); }
    @Override public double getBalance(String playerName) { return getBalance(plugin.getServer().getOfflinePlayer(playerName)); }
    @Override public double getBalance(OfflinePlayer player, String world) { return getBalance(player); }
    @Override public double getBalance(String playerName, String world) { return getBalance(playerName); }
    @Override public boolean has(OfflinePlayer player, double amount) { return getBalance(player) >= amount; }
    @Override public boolean has(String playerName, double amount) { return getBalance(playerName) >= amount; }
    @Override public boolean has(OfflinePlayer player, String world, double amount) { return has(player, amount); }
    @Override public boolean has(String playerName, String world, double amount) { return has(playerName, amount); }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) { return transact(player, -amount); }
    @Override public EconomyResponse withdrawPlayer(String playerName, double amount) { return withdrawPlayer(plugin.getServer().getOfflinePlayer(playerName), amount); }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer player, String world, double amount) { return withdrawPlayer(player, amount); }
    @Override public EconomyResponse withdrawPlayer(String playerName, String world, double amount) { return withdrawPlayer(playerName, amount); }
    @Override public EconomyResponse depositPlayer(OfflinePlayer player, double amount) { return transact(player, amount); }
    @Override public EconomyResponse depositPlayer(String playerName, double amount) { return depositPlayer(plugin.getServer().getOfflinePlayer(playerName), amount); }
    @Override public EconomyResponse depositPlayer(OfflinePlayer player, String world, double amount) { return depositPlayer(player, amount); }
    @Override public EconomyResponse depositPlayer(String playerName, String world, double amount) { return depositPlayer(playerName, amount); }
    private EconomyResponse transact(OfflinePlayer player, double delta) {
        if (!Double.isFinite(delta) || delta == 0) return new EconomyResponse(0, getBalance(player), EconomyResponse.ResponseType.FAILURE, "Invalid amount");
        boolean ok = delta > 0 ? plugin.depositCash(player, delta, "Vault API") : plugin.withdrawCash(player, -delta, "Vault API");
        double bal = getBalance(player);
        return new EconomyResponse(Math.abs(delta), bal, ok ? EconomyResponse.ResponseType.SUCCESS : EconomyResponse.ResponseType.FAILURE, ok ? null : "Insufficient funds or database error");
    }
    @Override public EconomyResponse createBank(String name, String player) { return unsupported(); }
    @Override public EconomyResponse deleteBank(String name) { return unsupported(); }
    @Override public EconomyResponse bankBalance(String name) { return unsupported(); }
    @Override public EconomyResponse bankHas(String name, double amount) { return unsupported(); }
    @Override public EconomyResponse bankWithdraw(String name, double amount) { return unsupported(); }
    @Override public EconomyResponse bankDeposit(String name, double amount) { return unsupported(); }
    @Override public EconomyResponse isBankOwner(String name, String playerName) { return unsupported(); }
    @Override public EconomyResponse isBankMember(String name, String playerName) { return unsupported(); }
    @Override public List<String> getBanks() { return List.of(); }
    @Override public boolean createPlayerAccount(OfflinePlayer player) { plugin.getCash(player); return true; }
    @Override public boolean createPlayerAccount(String playerName) { plugin.getCash(plugin.getServer().getOfflinePlayer(playerName)); return true; }
    @Override public boolean createPlayerAccount(OfflinePlayer player, String worldName) { return createPlayerAccount(player); }
    @Override public boolean createPlayerAccount(String playerName, String worldName) { return createPlayerAccount(playerName); }
    private EconomyResponse unsupported() { return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, "Bank accounts are separate UnifiedSMPPlugin accounts"); }
}