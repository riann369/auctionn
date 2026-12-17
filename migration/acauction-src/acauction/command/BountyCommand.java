/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.entity.Player
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.inventory.meta.SkullMeta
 */
package dev.acauction.command;

import dev.acauction.AuctionPlugin;
import dev.acauction.bounty.BountyManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class BountyCommand
implements CommandExecutor,
TabCompleter {
    private final AuctionPlugin p;

    public BountyCommand(AuctionPlugin p) {
        this.p = p;
    }

    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player)) {
            s.sendMessage("Only players.");
            return true;
        }
        Player pl = (Player)s;
        if (a.length == 0) {
            this.open(pl);
            return true;
        }
        if ((a[0].equalsIgnoreCase("set") || a[0].equalsIgnoreCase("add")) && a.length == 3) {
            double amount;
            OfflinePlayer target = Bukkit.getOfflinePlayer((String)a[1]);
            try {
                amount = Double.parseDouble(a[2].replace(',', '.'));
            }
            catch (Exception ex) {
                pl.sendMessage("\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /bounty set <\u0438\u0433\u0440\u043e\u043a> <\u0441\u0443\u043c\u043c\u0430>");
                return true;
            }
            if (!this.p.bounties().add(pl, target, amount)) {
                pl.sendMessage("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043f\u043e\u0441\u0442\u0430\u0432\u0438\u0442\u044c \u043d\u0430\u0433\u0440\u0430\u0434\u0443: \u043f\u0440\u043e\u0432\u0435\u0440\u044c \u0441\u0443\u043c\u043c\u0443 \u0438 \u0431\u0430\u043b\u0430\u043d\u0441.");
                return true;
            }
            pl.sendMessage("\u041d\u0430\u0433\u0440\u0430\u0434\u0430 \u043d\u0430 " + a[1] + " \u0443\u0432\u0435\u043b\u0438\u0447\u0435\u043d\u0430 \u043d\u0430 " + amount + " MONEY.");
            return true;
        }
        pl.sendMessage("\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0438\u0435: /bounty | /bounty set <\u0438\u0433\u0440\u043e\u043a> <\u0441\u0443\u043c\u043c\u0430>");
        return true;
    }

    private void open(Player player) {
        ArrayList<BountyManager.Bounty> rows = new ArrayList<BountyManager.Bounty>(this.p.bounties().all());
        rows.sort(Comparator.comparingDouble(BountyManager.Bounty::amount).reversed());
        Inventory inv = Bukkit.createInventory(null, (int)54, (Component)MiniMessage.miniMessage().deserialize((Object)"<gradient:#ffb347:#ff416c><bold>BAUNTY / \u0420\u041e\u0417\u042b\u0421\u041a</bold></gradient>"));
        int slot = 0;
        for (BountyManager.Bounty b : rows) {
            if (slot >= 45) break;
            OfflinePlayer owner = Bukkit.getOfflinePlayer((UUID)b.target());
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta)head.getItemMeta();
            meta.setOwningPlayer(owner);
            meta.displayName(MiniMessage.miniMessage().deserialize((Object)("<gradient:#ffb347:#ff416c>" + b.name() + "</gradient>")));
            meta.lore(List.of(MiniMessage.miniMessage().deserialize((Object)("<gray>\u041d\u0430\u0433\u0440\u0430\u0434\u0430: <gold>" + String.format(Locale.US, "%.2f", b.amount()) + " MONEY</gold>")), MiniMessage.miniMessage().deserialize((Object)"<dark_gray>\u0423\u0431\u0435\u0439 \u0446\u0435\u043b\u044c, \u0447\u0442\u043e\u0431\u044b \u043f\u043e\u043b\u0443\u0447\u0438\u0442\u044c \u043d\u0430\u0433\u0440\u0430\u0434\u0443</dark_gray>")));
            head.setItemMeta((ItemMeta)meta);
            inv.setItem(slot++, head);
        }
        player.openInventory(inv);
    }

    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) {
            return List.of("set", "add");
        }
        if (a.length == 2) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        return List.of();
    }
}

