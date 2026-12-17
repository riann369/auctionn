/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.PluginCommand
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.entity.Player
 *  org.bukkit.event.Listener
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.scheduler.BukkitTask
 */
package dev.acauction;

import dev.acauction.auction.AuctionService;
import dev.acauction.bounty.BountyListener;
import dev.acauction.bounty.BountyManager;
import dev.acauction.command.AcCommand;
import dev.acauction.command.BountyCommand;
import dev.acauction.command.MoneyCommand;
import dev.acauction.command.SmpSpawnCommand;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.currency.CurrencyType;
import dev.acauction.gui.AuctionHolder;
import dev.acauction.gui.GuiListener;
import dev.acauction.gui.JoinListener;
import dev.acauction.smp.SmpSpawnManager;
import dev.acauction.storage.Database;
import dev.acauction.text.Messages;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class AuctionPlugin
extends JavaPlugin {
    private Database database;
    private Messages messages;
    private CurrencyManager currencies;
    private AuctionService service;
    private BountyManager bounties;
    private SmpSpawnManager smpSpawnManager;
    private Object placeholderExpansion;
    private BukkitTask expireTask;
    private final Queue<Runnable> deferred = new ConcurrentLinkedQueue<Runnable>();

    public void onEnable() {
        PluginCommand smpSpawnCommand;
        PluginCommand bountyCommand;
        PluginCommand moneyCommand;
        this.saveDefaultConfig();
        this.messages = new Messages(this);
        this.database = new Database(this.getConfig(), this.getDataFolder(), this.getLogger());
        EnumMap<CurrencyType, Map<UUID, Double>> balances = new EnumMap<CurrencyType, Map<UUID, Double>>(CurrencyType.class);
        for (CurrencyType type : CurrencyType.values()) {
            balances.put(type, new HashMap());
        }
        try {
            this.getDataFolder().mkdirs();
            this.database.createTables();
            this.loadBalances(balances);
            this.currencies = new CurrencyManager(this, balances);
            this.service = new AuctionService(this);
            this.service.load();
            this.bounties = new BountyManager(this);
            this.bounties.load();
            this.smpSpawnManager = new SmpSpawnManager(this);
        }
        catch (RuntimeException e) {
            this.getLogger().log(Level.SEVERE, "\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0437\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u044c \u0445\u0440\u0430\u043d\u0438\u043b\u0438\u0449\u0435, \u043f\u043b\u0430\u0433\u0438\u043d \u043e\u0442\u043a\u043b\u044e\u0447\u0451\u043d", e);
            Bukkit.getPluginManager().disablePlugin((Plugin)this);
            return;
        }
        Bukkit.getPluginManager().registerEvents((Listener)new GuiListener(), (Plugin)this);
        Bukkit.getPluginManager().registerEvents((Listener)new JoinListener(this), (Plugin)this);
        Bukkit.getPluginManager().registerEvents((Listener)new BountyListener(this), (Plugin)this);
        Bukkit.getPluginManager().registerEvents((Listener)this.smpSpawnManager, (Plugin)this);
        AcCommand command = new AcCommand(this);
        PluginCommand pluginCommand = this.getCommand("ac");
        if (pluginCommand != null) {
            pluginCommand.setExecutor((CommandExecutor)command);
            pluginCommand.setTabCompleter((TabCompleter)command);
        }
        if ((moneyCommand = this.getCommand("money")) != null) {
            MoneyCommand executor = new MoneyCommand(this);
            moneyCommand.setExecutor((CommandExecutor)executor);
            moneyCommand.setTabCompleter((TabCompleter)executor);
        }
        if ((bountyCommand = this.getCommand("bounty")) != null) {
            BountyCommand executor = new BountyCommand(this);
            bountyCommand.setExecutor((CommandExecutor)executor);
            bountyCommand.setTabCompleter((TabCompleter)executor);
        }
        if ((smpSpawnCommand = this.getCommand("smpspawnset")) != null) {
            smpSpawnCommand.setExecutor((CommandExecutor)new SmpSpawnCommand(this, this.smpSpawnManager));
        }
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                Class<?> expansionClass = Class.forName("dev.acauction.placeholder.AcAuctionExpansion");
                Object expansion = expansionClass.getConstructor(AuctionPlugin.class).newInstance(new Object[]{this});
                expansionClass.getMethod("register", new Class[0]).invoke(expansion, new Object[0]);
                this.placeholderExpansion = expansion;
                this.getLogger().info("PlaceholderAPI: \u0437\u0430\u0440\u0435\u0433\u0438\u0441\u0442\u0440\u0438\u0440\u043e\u0432\u0430\u043d\u044b \u043f\u043b\u0435\u0439\u0441\u0445\u043e\u043b\u0434\u0435\u0440\u044b \u0431\u0430\u043b\u0430\u043d\u0441\u0430 AcAuction.");
            }
            catch (LinkageError | ReflectiveOperationException exception) {
                this.getLogger().log(Level.WARNING, "\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0437\u0430\u0440\u0435\u0433\u0438\u0441\u0442\u0440\u0438\u0440\u043e\u0432\u0430\u0442\u044c PlaceholderAPI expansion AcAuction", exception);
            }
        } else {
            this.getLogger().info("PlaceholderAPI \u043d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d: \u043f\u043b\u0435\u0439\u0441\u0445\u043e\u043b\u0434\u0435\u0440\u044b \u0431\u0430\u043b\u0430\u043d\u0441\u0430 \u0431\u0443\u0434\u0443\u0442 \u0434\u043e\u0441\u0442\u0443\u043f\u043d\u044b \u043f\u043e\u0441\u043b\u0435 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u043a\u0438 PlaceholderAPI.");
        }
        this.startExpireTask();
        this.getLogger().info("\u0410\u0443\u043a\u0446\u0438\u043e\u043d \u0437\u0430\u043f\u0443\u0449\u0435\u043d, \u0430\u043a\u0442\u0438\u0432\u043d\u044b\u0445 \u043b\u043e\u0442\u043e\u0432: " + this.service.all().size());
    }

    public void onDisable() {
        if (this.expireTask != null) {
            this.expireTask.cancel();
        }
        if (this.placeholderExpansion != null) {
            try {
                this.placeholderExpansion.getClass().getMethod("unregister", new Class[0]).invoke(this.placeholderExpansion, new Object[0]);
            }
            catch (LinkageError | ReflectiveOperationException exception) {
                this.getLogger().log(Level.FINE, "\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0441\u043d\u044f\u0442\u044c PlaceholderAPI expansion AcAuction", exception);
            }
            this.placeholderExpansion = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof AuctionHolder)) continue;
            player.closeInventory();
        }
        if (this.database != null) {
            for (int i = 0; i < 3; ++i) {
                Runnable task;
                this.database.awaitIdle();
                while ((task = this.deferred.poll()) != null) {
                    try {
                        task.run();
                    }
                    catch (RuntimeException e) {
                        this.getLogger().log(Level.SEVERE, "\u041e\u0448\u0438\u0431\u043a\u0430 \u043f\u0440\u0438 \u0437\u0430\u0432\u0435\u0440\u0448\u0435\u043d\u0438\u0438 \u043e\u043f\u0435\u0440\u0430\u0446\u0438\u0438", e);
                    }
                }
            }
            this.database.close();
        }
    }

    private void loadBalances(Map<CurrencyType, Map<UUID, Double>> balances) {
        this.database.submit(c -> {
            try (Statement statement = c.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT player, currency, amount FROM ac_balances");){
                while (rs.next()) {
                    CurrencyType.parse(rs.getString(2)).ifPresent(type -> {
                        try {
                            ((Map)balances.get(type)).put(UUID.fromString(rs.getString(1)), rs.getDouble(3));
                        }
                        catch (Exception exception) {
                            // empty catch block
                        }
                    });
                }
            }
            return null;
        }).join();
    }

    private void startExpireTask() {
        if (this.expireTask != null) {
            this.expireTask.cancel();
        }
        long period = Math.max(5L, this.getConfig().getLong("auction.expire-check-seconds", 30L)) * 20L;
        this.expireTask = Bukkit.getScheduler().runTaskTimer((Plugin)this, this.service::expireTick, period, period);
    }

    public void reloadAll() {
        this.reloadConfig();
        this.currencies.reload();
        this.startExpireTask();
    }

    public void sync(Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
            return;
        }
        if (this.isEnabled()) {
            try {
                Bukkit.getScheduler().runTask((Plugin)this, task);
                return;
            }
            catch (RuntimeException runtimeException) {
                // empty catch block
            }
        }
        this.deferred.add(task);
    }

    public Database database() {
        return this.database;
    }

    public Messages messages() {
        return this.messages;
    }

    public CurrencyManager currencies() {
        return this.currencies;
    }

    public AuctionService service() {
        return this.service;
    }

    public BountyManager bounties() {
        return this.bounties;
    }
}

