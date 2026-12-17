#!/usr/bin/env python3
from pathlib import Path
import shutil, re

ROOT = Path(".")
OUT = ROOT / "SMP"
JAVA = OUT / "src/main/java"
RES = OUT / "src/main/resources"
if OUT.exists():
    shutil.rmtree(OUT)
JAVA.mkdir(parents=True)
RES.mkdir(parents=True)

def write(rel, content):
    p = JAVA / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")

# 1) EconomySMP becomes the single Paper JavaPlugin host.
eco = ROOT / "EconomySMP/src/main/java/ru/riann369/economysmp"
main = (eco / "EconomySMP.java").read_text(encoding="utf-8")
main = main.replace("package ru.riann369.economysmp;", "package ru.riann369.smp;")
main = main.replace("public final class EconomySMP extends JavaPlugin", "public final class UnifiedSMPPlugin extends JavaPlugin")
main = main.replace("    private Connection db;", "    private Connection db;\n    private ru.clans.ClansPlugin clansModule;\n    private dev.acauction.AuctionPlugin auctionModule;")
main = main.replace("@Override public void onEnable() {", """@Override public void onEnable() {
        migrateLegacyEconomyFiles();
        enableEconomy();
        if (!isEnabled()) return;
        try {
            clansModule = new ru.clans.ClansPlugin(this);
            clansModule.onEnable();
        } catch (Exception e) {
            getLogger().severe("Clans module startup failed: " + e.getMessage());
            e.printStackTrace();
        }
        try {
            auctionModule = new dev.acauction.AuctionPlugin(this);
            auctionModule.onEnable();
        } catch (Exception e) {
            getLogger().severe("Auction module startup failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void migrateLegacyEconomyFiles() {
        File legacy = new File(getDataFolder().getParentFile(), "EconomySMP");
        if (!legacy.isDirectory()) return;
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        for (String name : new String[]{"config.yml", "shops.yml", "economy.db", "economy.db-wal", "economy.db-shm"}) {
            File from = new File(legacy, name), to = new File(getDataFolder(), name);
            if (from.isFile() && !to.exists()) {
                try { java.nio.file.Files.copy(from.toPath(), to.toPath()); }
                catch (Exception e) { getLogger().warning("Legacy EconomySMP file not copied (" + name + "): " + e.getMessage()); }
            }
        }
    }

    private void enableEconomy() {""")
main = main.replace("@Override public void onDisable() { try { if (db != null && !db.isClosed()) db.close(); } catch (SQLException ignored) {} }",
"""@Override public void onDisable() {
        if (auctionModule != null) auctionModule.onDisable();
        if (clansModule != null) clansModule.onDisable();
        try { if (db != null && !db.isClosed()) db.close(); } catch (SQLException ignored) {}
    }""")
# Ensure the module bootstrap is not duplicated and preserve the original economy methods.
write("ru/riann369/smp/UnifiedSMPPlugin.java", main)

api = (eco / "EconomySMPAPI.java").read_text(encoding="utf-8")
api = api.replace("package ru.riann369.economysmp;", "package ru.riann369.smp;")
api = re.sub(r"\bEconomySMP\b", "UnifiedSMPPlugin", api)
api = api.replace('getPlugin("UnifiedSMPPlugin")', 'getPlugin("SMP")')
write("ru/riann369/smp/EconomySMPAPI.java", api)

vault = (eco / "VaultEconomy.java").read_text(encoding="utf-8")
vault = vault.replace("package ru.riann369.economysmp;", "package ru.riann369.smp;")
vault = re.sub(r"\bEconomySMP\b", "UnifiedSMPPlugin", vault)
vault = vault.replace('return "UnifiedSMPPlugin";', 'return "EconomySMP";')
write("ru/riann369/smp/VaultEconomy.java", vault)

# Copy EconomySMP defaults.
for name in ("config.yml", "shops.yml"):
    src = ROOT / "EconomySMP/src/main/resources" / name
    if src.exists(): shutil.copy2(src, RES / name)

# 2) Clans becomes an internal module. Existing ClansPlugin references remain a facade.
clans_root = ROOT / "Clans-src/src/main"
clans_java = clans_root / "java"
for src in clans_java.rglob("*.java"):
    if src.name == "ClansPlugin.java" or src.name == "AcAuctionEconomy.java":
        continue
    text = src.read_text(encoding="utf-8")
    if src.name == "ClanStorage.java":
        text = text.replace("import org.bukkit.plugin.java.JavaPlugin;", "import ru.riann369.smp.UnifiedSMPPlugin;")
        text = text.replace("ClanStorage(JavaPlugin plugin)", "ClanStorage(UnifiedSMPPlugin plugin)")
        text = text.replace('File database = new File(plugin.getDataFolder(), "clans.db");',
                            'File clansFolder = new File(plugin.getDataFolder().getParentFile(), "Clans");\n        File database = new File(clansFolder, "clans.db");')
        text = text.replace("if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs())",
                            "if (!clansFolder.exists() && !clansFolder.mkdirs())")
    if src.name == "TelegramBot.java":
        text = text.replace("import org.bukkit.plugin.java.JavaPlugin;", "import ru.riann369.smp.UnifiedSMPPlugin;")
        text = text.replace("private final JavaPlugin plugin;", "private final UnifiedSMPPlugin plugin;")
        text = text.replace("TelegramBot(JavaPlugin plugin,", "TelegramBot(UnifiedSMPPlugin plugin,")
    if src.name == "ClansExpansion.java":
        text = text.replace("import org.bukkit.plugin.java.JavaPlugin;", "import ru.riann369.smp.UnifiedSMPPlugin;")
        text = text.replace("private final JavaPlugin plugin;", "private final UnifiedSMPPlugin plugin;")
        text = text.replace("ClansExpansion(JavaPlugin plugin,", "ClansExpansion(UnifiedSMPPlugin plugin,")
    if src.name == "ClanCommand.java":
        text = text.replace("EconomySMPEconomy", "AcAuctionEconomy")
        text = text.replace("Bukkit.getScheduler().runTaskLater(plugin,", "Bukkit.getScheduler().runTaskLater(plugin.host(),")
    if src.name == "ClanChatListener.java":
        text = text.replace("Bukkit.getScheduler().runTask(plugin,", "Bukkit.getScheduler().runTask(plugin.host(),")
    if "JavaPlugin" in text:
        text = text.replace("import org.bukkit.plugin.java.JavaPlugin;", "import ru.clans.ClansPlugin;")
        text = text.replace("JavaPlugin", "ClansPlugin")
    rel = src.relative_to(clans_java)
    write(str(rel).replace("\\", "/"), text)

clans_module = r'''package ru.clans;

import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.event.Listener;
import ru.riann369.smp.UnifiedSMPPlugin;
import ru.clans.command.ClanCommand;
import ru.clans.command.ClanAdminCommand;
import ru.clans.economy.AcAuctionEconomy;
import ru.clans.listener.ClanCombatListener;
import ru.clans.listener.ClanChatListener;
import ru.clans.gui.ClanMenu;
import ru.clans.storage.ClanStorage;
import ru.clans.telegram.TelegramBot;
import ru.clans.placeholder.ClansExpansion;
import java.io.*;
import java.util.logging.Logger;

public final class ClansPlugin {
    private final UnifiedSMPPlugin host;
    private final File dataFolder;
    private FileConfiguration config;
    private ClanStorage storage;
    private AcAuctionEconomy economy;
    private TelegramBot telegram;

    public ClansPlugin(UnifiedSMPPlugin host) {
        this.host = host;
        this.dataFolder = new File(host.getDataFolder().getParentFile(), "Clans");
    }
    public void saveDefaultConfig() {
        if (!dataFolder.exists()) dataFolder.mkdirs();
        File file = new File(dataFolder, "config.yml");
        if (!file.exists()) {
            try (InputStream in = host.getResource("clans-config.yml")) {
                if (in != null) java.nio.file.Files.copy(in, file.toPath());
            } catch (Exception e) { host.getLogger().warning("Cannot create Clans config: " + e.getMessage()); }
        }
        config = YamlConfiguration.loadConfiguration(file);
    }
    public FileConfiguration getConfig() { if (config == null) saveDefaultConfig(); return config; }
    public File getDataFolder() { return dataFolder; }
    public UnifiedSMPPlugin host() { return host; }
    public void reloadConfig() { config = YamlConfiguration.loadConfiguration(new File(dataFolder, "config.yml")); }
    public Logger getLogger() { return host.getLogger(); }
    public Server getServer() { return host.getServer(); }
    public PluginCommand getCommand(String name) { return host.getCommand(name); }
    public PluginDescriptionFile getDescription() { return host.getDescription(); }
    public String getName() { return "Clans"; }

    public void onEnable() {
        saveDefaultConfig();
        try { storage = new ClanStorage(host); storage.initialize(); }
        catch (Exception e) { getLogger().severe("Не удалось открыть базу Clans: " + e.getMessage()); return; }
        economy = new AcAuctionEconomy();
        getLogger().info(economy.status());
        var cmd = getCommand("clan");
        if (cmd == null) throw new IllegalStateException("Команда clan отсутствует в plugin.yml");
        if (getConfig().getBoolean("telegram.enabled", false)) {
            String token = getConfig().getString("telegram.bot-token", "");
            if (token != null && !token.isBlank()) { telegram = new TelegramBot(host, storage, token); telegram.start(); }
            else getLogger().warning("Telegram включён, но bot-token пустой.");
        }
        var admin = getCommand("clanadmin");
        if (admin != null) { ClanAdminCommand executor = new ClanAdminCommand(this, storage); admin.setExecutor(executor); admin.setTabCompleter(executor); }
        ClanMenu menu = new ClanMenu(this, storage);
        ClanCommand executor = new ClanCommand(this, storage, economy, telegram, menu);
        cmd.setExecutor(executor); cmd.setTabCompleter(executor);
        host.getServer().getPluginManager().registerEvents(new ClanCombatListener(this, storage, economy, telegram), host);
        host.getServer().getPluginManager().registerEvents(new ClanChatListener(this, storage), host);
        host.getServer().getPluginManager().registerEvents(new ru.clans.listener.ClanStoreListener(this, storage), host);
        host.getServer().getPluginManager().registerEvents(menu, host);
        if (host.getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new ClansExpansion(host, storage).register();
            getLogger().info("PlaceholderAPI expansion зарегистрирован: %clans_*%");
        }
        getLogger().info("Clans module enabled.");
    }
    public void onDisable() { if (telegram != null) telegram.close(); if (storage != null) storage.close(); }
}
'''
write("ru/clans/ClansPlugin.java", clans_module)

economy_adapter = r'''package ru.clans.economy;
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
'''
write("ru/clans/economy/AcAuctionEconomy.java", economy_adapter)
clans_config = clans_root / "resources/config.yml"
if clans_config.exists(): shutil.copy2(clans_config, RES / "clans-config.yml")

# 3) Decompile AcAuction classes are included in migration/acauction-src by CI.
auction_root = ROOT / "migration/acauction-src/acauction"
if not auction_root.exists():
    raise SystemExit("Missing decompiled AcAuction sources. Run export-acauction-source workflow first.")
for src in auction_root.rglob("*.java"):
    if "libs" in src.parts or src.name in ("AuctionPlugin.java", "CurrencyManager.java", "MoneyCommand.java"):
        continue
    text = src.read_text(encoding="utf-8")
    rel = src.relative_to(auction_root)
    write("dev/acauction/" + str(rel).replace("\\", "/"), text)

# CFR emits several raw generic types and Object casts; restore intended Java types.
def patch_java(rel, replacements):
    p = JAVA / rel
    if not p.exists(): return
    t = p.read_text(encoding="utf-8")
    for old, new in replacements:
        if old not in t: print("WARN: patch anchor missing", rel, old[:80])
        t = t.replace(old, new)
    p.write_text(t, encoding="utf-8")

patch_java("dev/acauction/auction/AuctionService.java", [
    ("List raw = this.plugin.database().submit(c -> {", "List<RawListing> raw = this.plugin.database().<List<RawListing>>submit(c -> {"),
    ("HashMap leftover = online.getInventory().addItem(new ItemStack[]{item.clone()});", "Map<Integer, ItemStack> leftover = online.getInventory().addItem(new ItemStack[]{item.clone()});"),
    ("return this.plugin.database().submit(c -> {\n            HashSet<Long> claimed", "return this.plugin.database().<Set<Long>>submit(c -> {\n            HashSet<Long> claimed"),
    ("Iterator i$ = ids.iterator();", "Iterator<Long> i$ = ids.iterator();"),
    ("long id = (Long)i$.next();", "long id = i$.next();"),
])
patch_java("dev/acauction/bounty/BountyManager.java", [
    ("List rows = this.plugin.database().submit(c -> {", "List<Bounty> rows = this.plugin.database().<List<Bounty>>submit(c -> {"),
    ("rows.forEach(b -> this.cache.put(b.target(), (Bounty)b));", "rows.forEach(b -> this.cache.put(b.target(), b));"),
    (".deserialize((Object)(", ".deserialize("),
    ('victim.getName() + "!")));', 'victim.getName() + "!"));'),
])
patch_java("dev/acauction/command/AcCommand.java", [
    ("Player target = Bukkit.getPlayerExact((String)args[3]);", "OfflinePlayer target = Bukkit.getPlayerExact((String)args[3]);"),
])
patch_java("dev/acauction/command/BountyCommand.java", [
    (".deserialize((Object)", ".deserialize("),
])
patch_java("dev/acauction/gui/Gui.java", [
    ("ArrayList<Object> lore = meta.lore() == null ? new ArrayList<Object>() : new ArrayList(meta.lore());", "ArrayList<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());"),
])
patch_java("dev/acauction/text/TextFormatter.java", [
    ("MM.deserialize((Object)(s == null ? \"\" : s))", "MM.deserialize(s == null ? \"\" : s)"),
])

currency = r'''package dev.acauction.currency;
import dev.acauction.AuctionPlugin;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import ru.riann369.smp.EconomySMPAPI;

/** AcAuction compatibility facade backed exclusively by the unified SMP wallet. */
public final class CurrencyManager {
    private final AuctionPlugin plugin;
    public CurrencyManager(AuctionPlugin plugin, Map<CurrencyType, Map<UUID, Double>> loaded) {
        this.plugin = plugin;
        Map<UUID, Double> legacy = loaded == null ? Map.of() : loaded.getOrDefault(CurrencyType.MONEY, Map.of());
        for (var entry : legacy.entrySet()) {
            UUID id = entry.getKey(); Double amount = entry.getValue();
            if (id == null || amount == null || !Double.isFinite(amount) || amount <= 0) continue;
            boolean ok = EconomySMPAPI.depositCashOnce(Bukkit.getOfflinePlayer(id), amount,
                "AcAuction legacy wallet import", "acauction-wallet-import:" + id);
            if (!ok) plugin.getLogger().severe("Legacy AcAuction balance import failed for " + id);
        }
    }
    public void reload() {}
    public boolean available(CurrencyType type) { return type == CurrencyType.MONEY && plugin.getConfig().getBoolean("currencies.money.enabled", true) && EconomySMPAPI.get() != null; }
    public double balance(CurrencyType type, OfflinePlayer player) { return type == CurrencyType.MONEY && EconomySMPAPI.get() != null ? EconomySMPAPI.cash(player) : 0; }
    public double round(CurrencyType type, double value) { return Math.round(value * 100.0) / 100.0; }
    public String format(CurrencyType type, double value) { return String.format(java.util.Locale.US, "%.2f%s", value, plugin.getConfig().getString("settings.currency-symbol", "₽")); }
    public String name(CurrencyType type) { return type == CurrencyType.MONEY ? "MONEY" : "DISABLED"; }
    public boolean withdraw(CurrencyType type, OfflinePlayer player, double amount) { return available(type) && Double.isFinite(amount) && amount > 0 && EconomySMPAPI.withdraw(player, amount, "Auction purchase"); }
    public boolean deposit(CurrencyType type, OfflinePlayer player, double amount) { return available(type) && Double.isFinite(amount) && amount > 0 && EconomySMPAPI.deposit(player, amount, "Auction payout"); }
    public boolean hasBalance(UUID id) { return true; }
    public double balance(UUID id) { return balance(CurrencyType.MONEY, Bukkit.getOfflinePlayer(id)); }
    public boolean withdraw(UUID id, double amount) { return withdraw(CurrencyType.MONEY, Bukkit.getOfflinePlayer(id), amount); }
    public void deposit(UUID id, double amount) { deposit(CurrencyType.MONEY, Bukkit.getOfflinePlayer(id), amount); }
}
'''
write("dev/acauction/currency/CurrencyManager.java", currency)

auction_facade = r'''package dev.acauction;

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
'''
write("dev/acauction/AuctionPlugin.java", auction_facade)

# Join listener scheduler must be owned by the real Bukkit plugin, not the facade.
join = JAVA / "dev/acauction/gui/JoinListener.java"
if join.exists():
    text = join.read_text(encoding="utf-8").replace("(Plugin)this.plugin", "(Plugin)this.plugin.host()")
    join.write_text(text, encoding="utf-8")

# 4) Unified plugin descriptor and Maven build.
plugin_yml = """name: SMP
version: 1.0.0
main: ru.riann369.smp.UnifiedSMPPlugin
api-version: '1.21'
author: riann369
description: Unified SMP economy, auction, clans, bounty and shops
softdepend: [Essentials, Vault, PlaceholderAPI, Citizens, WorldGuard]
commands:
  balance:
    aliases: [bal]
    description: Show cash and bank balance
  bank:
    description: Bank account operations
  pay:
    description: Send cash to another player
  paytoggle:
    description: Toggle incoming payments
  baltop:
    description: Richest players leaderboard
  money:
    description: Unified economy administration
  esmp:
    aliases: [economysmp, emoney]
    description: Economy administration
  shop:
    description: Open resource vendor
  npcshop:
    aliases: [shopnpc]
    description: NPC resource vendor
  ac:
    aliases: [auction, ah]
    description: Auction menu
  bounty:
    aliases: [bouty]
    description: Player bounty system
  smpspawnset:
    description: Set SMP respawn point
  clan:
    aliases: [clans]
    description: Clan commands
  clanadmin:
    description: Clan administration
    permission: clans.admin
permissions:
  economysmp.admin:
    default: op
  economysmp.shop:
    default: true
  economysmp.bypass.world:
    default: op
  ac.use:
    default: true
  ac.sell:
    default: true
  ac.search:
    default: true
  ac.view.player:
    default: true
  ac.admin:
    default: op
  ac.limit.unlimited:
    default: op
  bounty.admin:
    default: op
  ac.smp.spawn.set:
    default: op
  clans.admin:
    default: op
"""
(RES / "plugin.yml").write_text(plugin_yml, encoding="utf-8")

# Minimal AcAuction defaults for a clean test install; existing plugins/AcAuction/config.yml wins.
ac_cfg = """settings:
  currency-symbol: "⛃"
  starting-money: 1000
auction:
  expire-check-seconds: 30
  default-limit: 5
  allow-creative: false
  duration-hours: 48
  blocked-materials: []
currencies:
  money:
    enabled: true
    min-price: 1
    max-price: 1000000000
    commission-percent: 5
messages:
  prefix: "<gradient:#36D1DC:#5B86E5>Аукцион</gradient> <dark_gray>»</dark_gray> "
"""
(RES / "acauction-config.yml").write_text(ac_cfg, encoding="utf-8")

pom = """<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
 xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
 <modelVersion>4.0.0</modelVersion>
 <groupId>ru.riann369</groupId><artifactId>smp</artifactId><version>1.0.0</version>
 <properties><maven.compiler.release>21</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties>
 <repositories>
  <repository><id>papermc</id><url>https://repo.papermc.io/repository/maven-public/</url></repository>
  <repository><id>jitpack</id><url>https://jitpack.io</url></repository>
  <repository><id>placeholderapi</id><url>https://repo.extendedclip.com/content/repositories/placeholderapi/</url></repository>
 </repositories>
 <dependencies>
  <dependency><groupId>io.papermc.paper</groupId><artifactId>paper-api</artifactId><version>1.21.11-R0.1-SNAPSHOT</version><scope>provided</scope></dependency>
  <dependency><groupId>com.github.MilkBowl</groupId><artifactId>VaultAPI</artifactId><version>1.7</version><scope>provided</scope></dependency>
  <dependency><groupId>me.clip</groupId><artifactId>placeholderapi</artifactId><version>2.11.6</version><scope>provided</scope></dependency>
  <dependency><groupId>org.xerial</groupId><artifactId>sqlite-jdbc</artifactId><version>3.50.3.0</version></dependency>
  <dependency><groupId>com.google.code.gson</groupId><artifactId>gson</artifactId><version>2.13.1</version></dependency>
 </dependencies>
 <build><plugins>
  <plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-compiler-plugin</artifactId><version>3.14.1</version><configuration><release>21</release></configuration></plugin>
  <plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-shade-plugin</artifactId><version>3.6.0</version><executions><execution><phase>package</phase><goals><goal>shade</goal></goals><configuration><createDependencyReducedPom>false</createDependencyReducedPom><transformers><transformer implementation="org.apache.maven.plugins.shade.resource.ServicesResourceTransformer"/></transformers><relocations><relocation><pattern>org.sqlite</pattern><shadedPattern>ru.riann369.smp.libs.sqlite</shadedPattern></relocation></relocations></configuration></execution></executions></plugin>
 </plugins></build>
</project>
"""
(OUT / "pom.xml").write_text(pom, encoding="utf-8")
(OUT / ".gitignore").write_text("target/\n", encoding="utf-8")
(OUT / "README.md").write_text("""# SMP — единый Paper-плагин

В одном JAR объединены:
- EconomySMP: cash, bank, переводы, Vault, награды, магазины и SQLite ledger;
- AcAuction: аукцион, хранилище лотов, bounty и SMP spawn;
- Clans: кланы, территория, войны, чат, хранилище и Telegram.

## Установка на тестовый сервер
1. Останови сервер.
2. Убери старые JAR EconomySMP, Clans и AcAuction из папки plugins. Их папки данных не удаляй.
3. Положи только SMP-1.0.0.jar в plugins.
4. Оставь Vault и PlaceholderAPI, если используешь их. EssentialsX можно оставить для homes/warps/kits.
5. В plugins/Essentials/config.yml добавь в существующий disabled-commands список: balance, bal, pay, baltop, balancetop, money, sell, eco, economy.
6. Запусти сервер. SMP перенесёт economy.db/config.yml/shops.yml в plugins/SMP, продолжит использовать plugins/Clans/clans.db и plugins/AcAuction/auction.db, а старые AcAuction MONEY-балансы импортирует в общий кошелёк однократно.

## Команды
Экономика: /balance, /bank, /pay, /paytoggle, /baltop, /money, /esmp, /shop, /npcshop.
Аукцион: /ac, /auction, /ah, /bounty, /smpspawnset.
Кланы: /clan, /clans, /clanadmin.

Не запускай старые JAR одновременно с SMP: это вызовет повторную регистрацию команд и событий.
Это тестовая сборка; перед постоянным использованием проверь запуск Paper, Vault provider, баланс, покупку/продажу лота, bounty и операции кланового банка.
""", encoding="utf-8")
print("Assembled unified SMP project", sum(1 for _ in JAVA.rglob("*.java")), "Java sources")
