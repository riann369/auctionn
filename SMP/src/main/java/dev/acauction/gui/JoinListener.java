/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.plugin.Plugin
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

public final class JoinListener
implements Listener {
    private final AuctionPlugin plugin;

    public JoinListener(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!this.plugin.currencies().hasBalance(player.getUniqueId())) {
            this.plugin.currencies().deposit(CurrencyType.MONEY, (OfflinePlayer)player, Math.max(0.0, this.plugin.getConfig().getDouble("settings.starting-money", 1000.0)));
        }
        Bukkit.getScheduler().runTaskLater((Plugin)this.plugin.host(), () -> {
            if (player.isOnline()) {
                this.plugin.service().notifyJoin(player);
            }
        }, 40L);
    }
}

