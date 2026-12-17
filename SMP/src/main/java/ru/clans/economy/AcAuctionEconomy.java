package ru.clans.economy;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import ru.riann369.smp.EconomySMPAPI;
public final class AcAuctionEconomy {
    public boolean available() { return EconomySMPAPI.get() != null; }
    public String status() { return available() ? "SMP wallet connected" : "SMP economy unavailable"; }
    public double balance(Player player) { return EconomySMPAPI.cash((OfflinePlayer) player); }
    public boolean withdraw(Player player, double amount) { return EconomySMPAPI.withdraw(player, amount, "Clans transaction"); }
    public void deposit(Player player, double amount) {
        if (!EconomySMPAPI.deposit(player, amount, "Clans transaction"))
            throw new IllegalStateException("SMP economy rejected credit");
    }
}
