package dev.acauction;

import dev.acauction.auction.AuctionService;
import dev.acauction.bounty.BountyListener;
import dev.acauction.bounty.BountyManager;
import dev.acauction.command.AcCommand;
import dev.acauction.command.BountyCommand;
import dev.acauction.command.SmpSpawnCommand;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.currency.CurrencyType;
import dev.acauction.gui.AuctionHolder;
import dev.acauction.gui.GuiListener;
import dev.acauction.gui.JoinListener;
import dev.acauction.smp.SmpSpawnManager;
import dev.acauction.storage.Database;
import dev.acauction.text.Messages;
import java.io.*;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.scheduler.BukkitTask;
import ru.riann369.smp.UnifiedSMPPlugin;

public final class AuctionPlugin {
    private final UnifiedSMPPlugin host;
    private final File dataFolder;
    private FileConfiguration config;
    private Database database;
    private Messages messages;
    private CurrencyManager currencies;
    private AuctionService service;
    private BountyManager bounties;
    private SmpSpawnManager smpSpawnManager;
    private Object placeholderExpansion;
    private BukkitTask expireTask;
    private final Queue<Runnable> deferred = new ConcurrentLinkedQueue<>();
    private boolean enabled = true;

    public AuctionPlugin(UnifiedSMPPlugin host) {
        this.host = host;
        this.dataFolder = new File(host.getDataFolder().getParentFile(), "AcAuction");
    }
    public UnifiedSMPPlugin host() { return host; }
    public File getDataFolder() { return dataFolder; }
    public Logger getLogger() { return host.getLogger(); }
    public Server getServer() { return host.getServer(); }
    public PluginCommand getCommand(String name) { return host.getCommand(name); }
    public PluginDescriptionFile getDescription() { return host.getDescription(); }
    public String getName() { return "AcAuction"; }
    public boolean isEnabled() { return enabled && host.isEnabled(); }
    public FileConfiguration getConfig() { if (config == null) saveDefaultConfig(); return config; }
    public void saveDefaultConfig() {
        if (!dataFolder.exists()) dataFolder.mkdirs();
        File file = new File(dataFolder, "config.yml");
        if (!file.exists()) {
            try (InputStream in = host.getResource("acauction-config.yml")) {
                if (in != null) java.nio.file.Files.copy(in, file.toPath());
            } catch (Exception e) { getLogger().warning("Cannot create AcAuction config: " + e.getMessage()); }
        }
        config = YamlConfiguration.loadConfiguration(file);
    }
    public void reloadConfig() { config = YamlConfiguration.loadConfiguration(new File(dataFolder, "config.yml")); }
    public void saveConfig() {
        try { getConfig().save(new File(dataFolder, "config.yml")); }
        catch (IOException e) { getLogger().warning("Cannot save AcAuction config: " + e.getMessage()); }
    }

    public void onEnable() {
        PluginCommand bountyCommand, smpSpawnCommand;
        saveDefaultConfig();
        messages = new Messages(this);
        database = new Database(getConfig(), getDataFolder(), getLogger());
        EnumMap<CurrencyType, Map<UUID, Double>> balances = new EnumMap<>(CurrencyType.class);
        for (CurrencyType type : CurrencyType.values()) balances.put(type, new HashMap<>());
        try {
            getDataFolder().mkdirs();
            database.createTables();
            loadBalances(balances);
            currencies = new CurrencyManager(this, balances);
            service = new AuctionService(this);
            service.load();
            bounties = new BountyManager(this);
            bounties.load();
            smpSpawnManager = new SmpSpawnManager(this);
        } catch (RuntimeException e) {
            enabled = false;
            getLogger().severe("AcAuction module storage startup failed: " + e.getMessage());
            e.printStackTrace();
            if (database != null) database.close();
            return;
        }
        host.getServer().getPluginManager().registerEvents(new GuiListener(), host);
        host.getServer().getPluginManager().registerEvents(new JoinListener(this), host);
        host.getServer().getPluginManager().registerEvents(new BountyListener(this), host);
        host.getServer().getPluginManager().registerEvents(smpSpawnManager, host);
        AcCommand command = new AcCommand(this);
        PluginCommand ac = getCommand("ac");
        if (ac != null) { ac.setExecutor(command); ac.setTabCompleter(command); }
        if ((bountyCommand = getCommand("bounty")) != null) {
            BountyCommand executor = new BountyCommand(this);
            bountyCommand.setExecutor(executor); bountyCommand.setTabCompleter(executor);
        }
        if ((smpSpawnCommand = getCommand("smpspawnset")) != null)
            smpSpawnCommand.setExecutor(new SmpSpawnCommand(this, smpSpawnManager));
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                Class<?> c = Class.forName("dev.acauction.placeholder.AcAuctionExpansion");
                Object expansion = c.getConstructor(AuctionPlugin.class).newInstance(this);
                c.getMethod("register").invoke(expansion);
                placeholderExpansion = expansion;
            } catch (LinkageError | ReflectiveOperationException e) {
                getLogger().warning("AcAuction PlaceholderAPI expansion failed: " + e.getMessage());
            }
        }
        startExpireTask();
        getLogger().info("Auction module enabled; active listings: " + service.all().size());
    }

    private void loadBalances(Map<CurrencyType, Map<UUID, Double>> balances) {
        database.submit(c -> {
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT player,currency,amount FROM ac_balances")) {
                while (rs.next()) {
                    try {
                        CurrencyType type = CurrencyType.valueOf(rs.getString(2));
                        balances.get(type).put(UUID.fromString(rs.getString(1)), rs.getDouble(3));
                    } catch (Exception ignored) {}
                }
            }
            return null;
        }).join();
    }
    private void startExpireTask() {
        if (expireTask != null) expireTask.cancel();
        long period = Math.max(5L, getConfig().getLong("auction.expire-check-seconds", 30L)) * 20L;
        expireTask = Bukkit.getScheduler().runTaskTimer(host, service::expireTick, period, period);
    }
    public void reloadAll() { reloadConfig(); if (currencies != null) currencies.reload(); if (service != null) startExpireTask(); }
    public void sync(Runnable task) {
        if (Bukkit.isPrimaryThread()) { task.run(); return; }
        if (host.isEnabled()) { try { Bukkit.getScheduler().runTask(host, task); return; } catch (RuntimeException ignored) {} }
        deferred.add(task);
    }
    public Database database() { return database; }
    public Messages messages() { return messages; }
    public CurrencyManager currencies() { return currencies; }
    public AuctionService service() { return service; }
    public BountyManager bounties() { return bounties; }
    public void onDisable() {
        enabled = false;
        if (expireTask != null) expireTask.cancel();
        if (placeholderExpansion != null) {
            try { placeholderExpansion.getClass().getMethod("unregister").invoke(placeholderExpansion); }
            catch (Exception e) { getLogger().fine("Cannot unregister auction expansion: " + e.getMessage()); }
        }
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof AuctionHolder) p.closeInventory();
        if (database != null) {
            for (int i = 0; i < 3; i++) {
                database.awaitIdle();
                Runnable task;
                while ((task = deferred.poll()) != null) try { task.run(); } catch (RuntimeException e) { getLogger().severe(e.getMessage()); }
            }
            database.close();
        }
    }
}
