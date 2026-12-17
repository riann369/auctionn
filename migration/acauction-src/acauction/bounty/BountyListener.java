/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.entity.PlayerDeathEvent
 */
package dev.acauction.bounty;

import dev.acauction.AuctionPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

public final class BountyListener
implements Listener {
    private final AuctionPlugin plugin;

    public BountyListener(AuctionPlugin p) {
        this.plugin = p;
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void death(PlayerDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null) {
            this.plugin.bounties().payout(killer, e.getEntity());
        }
    }
}

