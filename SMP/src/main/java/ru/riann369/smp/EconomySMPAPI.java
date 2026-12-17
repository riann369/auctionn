package ru.riann369.smp;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

/** Public integration facade for Clans, Auction and other server plugins. */
public final class EconomySMPAPI {
    private EconomySMPAPI() {}
    public static UnifiedSMPPlugin get() {
        return Bukkit.getPluginManager().getPlugin("SMP") instanceof UnifiedSMPPlugin plugin && plugin.isEnabled() ? plugin : null;
    }
    public static double cash(OfflinePlayer player) { UnifiedSMPPlugin api=get(); if(api==null) throw new IllegalStateException("UnifiedSMPPlugin is not enabled"); return api.getCash(player); }
    public static double bank(OfflinePlayer player) { UnifiedSMPPlugin api=get(); if(api==null) throw new IllegalStateException("UnifiedSMPPlugin is not enabled"); return api.getBank(player); }
    public static boolean deposit(OfflinePlayer player,double amount,String reason) { UnifiedSMPPlugin api=get(); return api!=null && api.depositCash(player,amount,reason); }
    public static boolean withdraw(OfflinePlayer player,double amount,String reason) { UnifiedSMPPlugin api=get(); return api!=null && api.withdrawCash(player,amount,reason); }
    public static boolean depositCashOnce(OfflinePlayer player,double amount,String reason,String externalId) { UnifiedSMPPlugin api=get(); return api!=null && api.depositCashOnce(player,amount,reason,externalId); }
    public static boolean depositBank(OfflinePlayer player,double amount,String reason) { UnifiedSMPPlugin api=get(); return api!=null && api.depositBank(player,amount,reason); }
    public static boolean withdrawBank(OfflinePlayer player,double amount,String reason) { UnifiedSMPPlugin api=get(); return api!=null && api.withdrawBank(player,amount,reason); }
}
