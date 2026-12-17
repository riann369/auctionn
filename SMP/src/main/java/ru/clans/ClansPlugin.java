package ru.clans;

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
