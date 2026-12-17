/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.entity.Player
 */
package dev.acauction.command;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyType;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class MoneyCommand
implements CommandExecutor,
TabCompleter {
    private final AuctionPlugin p;

    public MoneyCommand(AuctionPlugin p) {
        this.p = p;
    }

    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player)) {
            s.sendMessage("Only players.");
            return true;
        }
        Player pl = (Player)s;
        if (a.length == 0) {
            s.sendMessage("\u0411\u0430\u043b\u0430\u043d\u0441: " + this.p.currencies().format(CurrencyType.MONEY, this.p.currencies().balance(CurrencyType.MONEY, (OfflinePlayer)pl)));
            return true;
        }
        if (a.length == 3 && a[0].equalsIgnoreCase("pay")) {
            double amount;
            Player target = Bukkit.getPlayerExact((String)a[1]);
            try {
                amount = Double.parseDouble(a[2].replace(',', '.'));
            }
            catch (Exception ex) {
                s.sendMessage("\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /money pay <\u0438\u0433\u0440\u043e\u043a> <\u0441\u0443\u043c\u043c\u0430>");
                return true;
            }
            if (target == null || target.equals((Object)pl) || !Double.isFinite(amount) || amount <= 0.0) {
                s.sendMessage("\u041d\u0435\u0432\u0435\u0440\u043d\u044b\u0439 \u0438\u0433\u0440\u043e\u043a \u0438\u043b\u0438 \u0441\u0443\u043c\u043c\u0430.");
                return true;
            }
            amount = this.p.currencies().round(CurrencyType.MONEY, amount);
            if (!this.p.currencies().withdraw(CurrencyType.MONEY, (OfflinePlayer)pl, amount)) {
                s.sendMessage("\u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u0434\u0435\u043d\u0435\u0433.");
                return true;
            }
            this.p.currencies().deposit(CurrencyType.MONEY, (OfflinePlayer)target, amount);
            s.sendMessage("\u041f\u0435\u0440\u0435\u0432\u0435\u0434\u0435\u043d\u043e " + amount + " MONEY \u0438\u0433\u0440\u043e\u043a\u0443 " + target.getName() + ".");
            target.sendMessage("\u041f\u043e\u043b\u0443\u0447\u0435\u043d\u043e " + amount + " MONEY \u043e\u0442 " + pl.getName() + ".");
            return true;
        }
        s.sendMessage("\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /money [pay <\u0438\u0433\u0440\u043e\u043a> <\u0441\u0443\u043c\u043c\u0430>]");
        return true;
    }

    public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        return args.length == 1 ? List.of("pay") : (args.length == 2 ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList() : List.of());
    }
}

