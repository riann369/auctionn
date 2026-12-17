/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.entity.Player
 */
package dev.acauction.command;

import dev.acauction.AuctionPlugin;
import dev.acauction.smp.SmpSpawnManager;
import dev.acauction.text.TextFormatter;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class SmpSpawnCommand
implements CommandExecutor {
    private final AuctionPlugin plugin;
    private final SmpSpawnManager manager;

    public SmpSpawnCommand(AuctionPlugin plugin, SmpSpawnManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            this.plugin.messages().send(sender, "players-only", new Object[0]);
            return true;
        }
        Player player = (Player)sender;
        if (!player.hasPermission("ac.smp.spawn.set")) {
            this.plugin.messages().send((CommandSender)player, "no-permission", new Object[0]);
            return true;
        }
        if (args.length != 0) {
            this.plugin.messages().send((CommandSender)player, "smp-spawn-usage", new Object[0]);
            return true;
        }
        this.manager.set(player);
        this.plugin.messages().send((CommandSender)player, "smp-spawn-set", "world", TextFormatter.sanitize(player.getWorld().getName()), "x", String.format(Locale.US, "%.1f", player.getLocation().getX()), "y", String.format(Locale.US, "%.1f", player.getLocation().getY()), "z", String.format(Locale.US, "%.1f", player.getLocation().getZ()));
        this.plugin.messages().sound(player, "success");
        return true;
    }
}

