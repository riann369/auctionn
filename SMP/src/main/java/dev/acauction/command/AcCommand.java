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
import dev.acauction.auction.AuctionService;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.currency.CurrencyType;
import dev.acauction.gui.MainMenu;
import dev.acauction.gui.MyLotsMenu;
import dev.acauction.gui.StorageMenu;
import dev.acauction.gui.ViewState;
import dev.acauction.model.Listing;
import dev.acauction.text.Messages;
import dev.acauction.text.TextFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class AcCommand
implements CommandExecutor,
TabCompleter {
    private final AuctionPlugin plugin;

    public AcCommand(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    private Player player(CommandSender sender, String permission) {
        if (!(sender instanceof Player)) {
            this.plugin.messages().send(sender, "players-only", new Object[0]);
            return null;
        }
        Player player = (Player)sender;
        if (!player.hasPermission(permission)) {
            this.plugin.messages().send(sender, "no-permission", new Object[0]);
            return null;
        }
        return player;
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Messages m = this.plugin.messages();
        if (args.length == 0) {
            Player player = this.player(sender, "ac.use");
            if (player != null) {
                new MainMenu(this.plugin, player, new ViewState()).open();
            }
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "sell": {
                this.sell(sender, args);
                break;
            }
            case "search": {
                this.search(sender, args);
                break;
            }
            case "player": 
            case "seller": {
                this.seller(sender, args);
                break;
            }
            case "my": {
                Player player = this.player(sender, "ac.use");
                if (player == null) break;
                new MyLotsMenu(this.plugin, player).open();
                break;
            }
            case "expired": 
            case "mail": {
                Player player = this.player(sender, "ac.use");
                if (player == null) break;
                StorageMenu.open(this.plugin, player);
                break;
            }
            case "balance": {
                Player player = this.player(sender, "ac.use");
                if (player == null) break;
                CurrencyManager cm = this.plugin.currencies();
                m.send((CommandSender)player, "balance", "money", cm.format(CurrencyType.MONEY, cm.balance(CurrencyType.MONEY, (OfflinePlayer)player)), "donate", cm.format(CurrencyType.DONATE, cm.balance(CurrencyType.DONATE, (OfflinePlayer)player)));
                break;
            }
            case "reload": {
                if (!sender.hasPermission("ac.admin")) {
                    m.send(sender, "no-permission", new Object[0]);
                    return true;
                }
                this.plugin.reloadAll();
                m.send(sender, "reloaded", new Object[0]);
                break;
            }
            case "admin": {
                this.admin(sender, args);
                break;
            }
            default: {
                m.send(sender, "usage", new Object[0]);
                if (!sender.hasPermission("ac.admin")) break;
                m.send(sender, "usage-admin", new Object[0]);
            }
        }
        return true;
    }

    private void sell(CommandSender sender, String[] args) {
        double price;
        Messages m = this.plugin.messages();
        Player player = this.player(sender, "ac.sell");
        if (player == null) {
            return;
        }
        if (args.length < 2) {
            m.send((CommandSender)player, "usage", new Object[0]);
            return;
        }
        try {
            price = Double.parseDouble(args[1].replace(',', '.'));
        }
        catch (NumberFormatException e) {
            m.send((CommandSender)player, "usage", new Object[0]);
            return;
        }
        CurrencyType type = CurrencyType.MONEY;
        if (args.length >= 3) {
            Optional<CurrencyType> parsed = CurrencyType.parse(args[2]);
            if (parsed.isEmpty()) {
                m.send((CommandSender)player, "bad-currency", new Object[0]);
                return;
            }
            type = parsed.get();
        }
        this.plugin.service().sell(player, price, type);
    }

    private void search(CommandSender sender, String[] args) {
        Player player = this.player(sender, "ac.search");
        if (player == null) {
            return;
        }
        if (args.length < 2) {
            this.plugin.messages().send((CommandSender)player, "usage", new Object[0]);
            return;
        }
        ViewState state = new ViewState();
        state.search = TextFormatter.sanitize(String.join((CharSequence)" ", Arrays.copyOfRange(args, 1, args.length))).trim();
        new MainMenu(this.plugin, player, state).open();
    }

    private void seller(CommandSender sender, String[] args) {
        Messages m = this.plugin.messages();
        Player player = this.player(sender, "ac.view.player");
        if (player == null) {
            return;
        }
        if (args.length < 2) {
            m.send((CommandSender)player, "usage", new Object[0]);
            return;
        }
        UUID id = null;
        for (Listing lot : this.plugin.service().all()) {
            if (!lot.sellerName().equalsIgnoreCase(args[1])) continue;
            id = lot.seller();
            break;
        }
        if (id == null) {
            m.send((CommandSender)player, "admin-not-found", new Object[0]);
            return;
        }
        ViewState state = new ViewState();
        state.seller = id;
        new MainMenu(this.plugin, player, state).open();
    }

    private void admin(CommandSender sender, String[] args) {
        Messages m = this.plugin.messages();
        AuctionService service = this.plugin.service();
        if (!sender.hasPermission("ac.admin")) {
            m.send(sender, "no-permission", new Object[0]);
            return;
        }
        if (args.length < 2) {
            m.send(sender, "usage-admin", new Object[0]);
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "remove": {
                long id;
                if (args.length < 3) {
                    m.send(sender, "usage-admin", new Object[0]);
                    return;
                }
                try {
                    id = Long.parseLong(args[2]);
                }
                catch (NumberFormatException e) {
                    m.send(sender, "usage-admin", new Object[0]);
                    return;
                }
                service.adminRemove(sender, id);
                break;
            }
            case "clear": {
                if (args.length < 3) {
                    m.send(sender, "usage-admin", new Object[0]);
                    return;
                }
                service.adminClear(sender, args[2]);
                break;
            }
            case "balance": {
                this.adminBalance(sender, args);
                break;
            }
            default: {
                m.send(sender, "usage-admin", new Object[0]);
            }
        }
    }

    private void adminBalance(CommandSender sender, String[] args) {
        double amount;
        Messages m = this.plugin.messages();
        CurrencyManager cm = this.plugin.currencies();
        if (args.length < 6) {
            m.send(sender, "usage-admin", new Object[0]);
            return;
        }
        boolean give = args[2].equalsIgnoreCase("give");
        if (!give && !args[2].equalsIgnoreCase("take")) {
            m.send(sender, "usage-admin", new Object[0]);
            return;
        }
        OfflinePlayer target = Bukkit.getPlayerExact((String)args[3]);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached((String)args[3]);
        }
        if (target == null) {
            m.send(sender, "admin-not-found", new Object[0]);
            return;
        }
        Optional<CurrencyType> type = CurrencyType.parse(args[4]);
        if (type.isEmpty()) {
            m.send(sender, "bad-currency", new Object[0]);
            return;
        }
        try {
            amount = Double.parseDouble(args[5].replace(',', '.'));
        }
        catch (NumberFormatException e) {
            m.send(sender, "usage-admin", new Object[0]);
            return;
        }
        if (!Double.isFinite(amount) || amount <= 0.0) {
            m.send(sender, "usage-admin", new Object[0]);
            return;
        }
        amount = cm.round(type.get(), amount);
        boolean ok = give ? cm.deposit(type.get(), (OfflinePlayer)target, amount) : cm.withdraw(type.get(), (OfflinePlayer)target, amount);
        m.send(sender, ok ? "balance-changed" : "error", "player", TextFormatter.sanitize(args[3]));
    }

    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        ArrayList<String> out = new ArrayList<String>();
        if (args.length == 1) {
            if (sender.hasPermission("ac.sell")) {
                out.add("sell");
            }
            if (sender.hasPermission("ac.search")) {
                out.add("search");
            }
            if (sender.hasPermission("ac.view.player")) {
                out.add("player");
                out.add("seller");
            }
            if (sender.hasPermission("ac.use")) {
                out.addAll(List.of("my", "expired", "mail", "balance"));
            }
            if (sender.hasPermission("ac.admin")) {
                out.add("reload");
                out.add("admin");
            }
            return AcCommand.match(out, args[0]);
        }
        boolean donate = this.plugin.getConfig().getBoolean("currencies.donate.enabled", true);
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "sell": {
                if (args.length != 3 || !sender.hasPermission("ac.sell")) break;
                out.add("money");
                if (!donate) break;
                out.add("donate");
                break;
            }
            case "player": 
            case "seller": {
                if (args.length != 2 || !sender.hasPermission("ac.view.player")) break;
                out.addAll(this.names());
                break;
            }
            case "admin": {
                if (!sender.hasPermission("ac.admin")) {
                    return out;
                }
                if (args.length == 2) {
                    out.addAll(List.of("remove", "clear", "balance"));
                    break;
                }
                if (args[1].equalsIgnoreCase("clear") && args.length == 3) {
                    out.addAll(this.names());
                    break;
                }
                if (!args[1].equalsIgnoreCase("balance")) break;
                if (args.length == 3) {
                    out.addAll(List.of("give", "take"));
                    break;
                }
                if (args.length == 4) {
                    out.addAll(this.names());
                    break;
                }
                if (args.length != 5) break;
                out.add("money");
                if (!donate) break;
                out.add("donate");
                break;
            }
        }
        return AcCommand.match(out, args[args.length - 1]);
    }

    private Set<String> names() {
        LinkedHashSet<String> names = new LinkedHashSet<String>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            names.add(online.getName());
        }
        for (Listing lot : this.plugin.service().all()) {
            names.add(lot.sellerName());
        }
        return names;
    }

    private static List<String> match(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }
}

