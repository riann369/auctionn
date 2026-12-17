package ru.clans;

import org.bukkit.plugin.java.JavaPlugin;
import ru.clans.command.ClanCommand;
import ru.clans.command.ClanAdminCommand;
import ru.clans.economy.AcAuctionEconomy;
import ru.clans.listener.ClanCombatListener;
import ru.clans.listener.ClanChatListener;
import ru.clans.gui.ClanMenu;
import ru.clans.storage.ClanStorage;
import ru.clans.telegram.TelegramBot;
import ru.clans.placeholder.ClansExpansion;

public final class ClansPlugin extends JavaPlugin {
    private ClanStorage storage;
    private AcAuctionEconomy economy;
    private TelegramBot telegram;
    @Override public void onEnable() {
        saveDefaultConfig();
        try { storage=new ClanStorage(this); storage.initialize(); }
        catch(Exception e){getLogger().severe("Не удалось открыть базу Clans: "+e.getMessage());getServer().getPluginManager().disablePlugin(this);return;}
        economy=new AcAuctionEconomy();
        getLogger().info(economy.status());
        var cmd=getCommand("clan");
        if(cmd==null)throw new IllegalStateException("Команда clan отсутствует в plugin.yml");
        if(getConfig().getBoolean("telegram.enabled",false)){
            String token=getConfig().getString("telegram.bot-token","");
            if(token!=null&&!token.isBlank()){telegram=new TelegramBot(this,storage,token);telegram.start();}
            else getLogger().warning("Telegram включён, но bot-token пустой.");
        }
        var admin=getCommand("clanadmin");
        if(admin!=null){ClanAdminCommand adminExecutor=new ClanAdminCommand(this,storage);admin.setExecutor(adminExecutor);admin.setTabCompleter(adminExecutor);}
        ClanMenu menu=new ClanMenu(this,storage);
        ClanCommand executor=new ClanCommand(this,storage,economy,telegram,menu);cmd.setExecutor(executor);cmd.setTabCompleter(executor);
        getServer().getPluginManager().registerEvents(new ClanCombatListener(this,storage,economy,telegram),this);
        getServer().getPluginManager().registerEvents(new ClanChatListener(this,storage),this);
        getServer().getPluginManager().registerEvents(new ru.clans.listener.ClanStoreListener(this,storage),this);
        getServer().getPluginManager().registerEvents(menu,this);
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new ClansExpansion(this, storage).register();
            getLogger().info("PlaceholderAPI expansion зарегистрирован: %clans_*%");
        }
        getLogger().info("Clans включён. SQLite готова.");
    }
    @Override public void onDisable(){if(telegram!=null)telegram.close();
        if(storage!=null)storage.close();}
}