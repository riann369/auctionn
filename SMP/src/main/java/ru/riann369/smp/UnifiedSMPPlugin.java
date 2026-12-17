package ru.riann369.smp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class UnifiedSMPPlugin extends JavaPlugin implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private Connection db;
    private ru.clans.ClansPlugin clansModule;
    private dev.acauction.AuctionPlugin auctionModule;
    private File shopsFile;
    private org.bukkit.configuration.file.FileConfiguration shops;
    private final Map<UUID, Long> payCooldown = new ConcurrentHashMap<>();
    private final Map<String, Long> blockRewardCooldown = new ConcurrentHashMap<>();
    private final Map<String, Long> killCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> lastKnown = new ConcurrentHashMap<>();
    private final Map<UUID, PendingSale> pendingSales = new ConcurrentHashMap<>();
    private final Map<UUID, String> playerNames = new ConcurrentHashMap<>();

    @Override public void onEnable() {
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

    private void enableEconomy() {
        saveDefaultConfig();
        shopsFile = new File(getDataFolder(), "shops.yml");
        if (!shopsFile.exists()) saveResource("shops.yml", false);
        shops = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(shopsFile);
        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) throw new IllegalStateException("Cannot create plugin folder");
            db = DriverManager.getConnection("jdbc:sqlite:" + new File(getDataFolder(), "economy.db").getAbsolutePath());
            try (Statement s = db.createStatement()) {
                s.executeUpdate("PRAGMA journal_mode=WAL");
                s.executeUpdate("PRAGMA foreign_keys=ON");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS accounts(uuid TEXT PRIMARY KEY, name TEXT NOT NULL, cash REAL NOT NULL DEFAULT 0, bank REAL NOT NULL DEFAULT 0, pay_enabled INTEGER NOT NULL DEFAULT 1)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS transactions(id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL, type TEXT NOT NULL, amount REAL NOT NULL, balance_after REAL NOT NULL, note TEXT, created_at INTEGER NOT NULL)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_transactions_uuid ON transactions(uuid, id DESC)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS external_operations(external_id TEXT PRIMARY KEY, created_at INTEGER NOT NULL)");
            }
        } catch (Exception e) { getLogger().severe("SQLite startup failed: " + e.getMessage()); getServer().getPluginManager().disablePlugin(this); return; }
        for (Player p : Bukkit.getOnlinePlayers()) ensureAccount(p);
        getServer().getPluginManager().registerEvents(this, this);
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            getServer().getServicesManager().register(net.milkbowl.vault.economy.Economy.class,
                    new VaultEconomy(this), this, org.bukkit.plugin.ServicePriority.Highest);
            getLogger().info("Vault bridge registered (cash account only; bank remains separate).");
        }
        getLogger().info("EconomySMP enabled. SQLite is the source of truth.");
    }

    @Override public void onDisable() {
        if (auctionModule != null) auctionModule.onDisable();
        if (clansModule != null) clansModule.onDisable();
        try { if (db != null && !db.isClosed()) db.close(); } catch (SQLException ignored) {}
    }

    private synchronized void ensureAccount(OfflinePlayer p) {
        try (PreparedStatement q = db.prepareStatement("INSERT OR IGNORE INTO accounts(uuid,name,cash,bank) VALUES(?,?,?,?)")) {
            q.setString(1, p.getUniqueId().toString()); q.setString(2, p.getName() == null ? "Unknown" : p.getName());
            q.setDouble(3, getConfig().getDouble("settings.starting-cash", 0)); q.setDouble(4, getConfig().getDouble("settings.starting-bank", 0)); q.executeUpdate();
        } catch (SQLException e) { getLogger().warning("Account create failed: " + e.getMessage()); }
        if (p.getName() != null) playerNames.put(p.getUniqueId(), p.getName());
    }
    @EventHandler public void onJoin(PlayerJoinEvent e) { ensureAccount(e.getPlayer()); }

    private synchronized double balance(UUID id, String column) {
        if (!column.equals("cash") && !column.equals("bank")) throw new IllegalArgumentException("Invalid account");
        try (PreparedStatement q = db.prepareStatement("SELECT " + column + " FROM accounts WHERE uuid=?")) {
            q.setString(1, id.toString()); try (ResultSet r = q.executeQuery()) { return r.next() ? r.getDouble(1) : 0; }
        } catch (SQLException e) { getLogger().warning(e.getMessage()); return 0; }
    }
    public double getCash(OfflinePlayer p) { ensureAccount(p); return balance(p.getUniqueId(), "cash"); }
    public double getBank(OfflinePlayer p) { ensureAccount(p); return balance(p.getUniqueId(), "bank"); }

    private synchronized boolean change(UUID id, String account, double delta, String type, String note) {
        if ((!account.equals("cash") && !account.equals("bank")) || !Double.isFinite(delta)) return false;
        try {
            db.setAutoCommit(false);
            double before;
            try (PreparedStatement q = db.prepareStatement("SELECT " + account + " FROM accounts WHERE uuid=?")) {
                q.setString(1, id.toString()); try (ResultSet r = q.executeQuery()) { if (!r.next()) { db.rollback(); return false; } before = r.getDouble(1); }
            }
            double after = before + delta;
            if (after < -0.000001 || !Double.isFinite(after)) { db.rollback(); return false; }
            try (PreparedStatement u = db.prepareStatement("UPDATE accounts SET " + account + "=? WHERE uuid=?")) {
                u.setDouble(1, Math.max(0, after)); u.setString(2, id.toString()); u.executeUpdate();
            }
            try (PreparedStatement t = db.prepareStatement("INSERT INTO transactions(uuid,type,amount,balance_after,note,created_at) VALUES(?,?,?,?,?,?)")) {
                t.setString(1, id.toString()); t.setString(2, type); t.setDouble(3, delta); t.setDouble(4, after); t.setString(5, note); t.setLong(6, System.currentTimeMillis()); t.executeUpdate();
            }
            db.commit(); return true;
        } catch (SQLException e) { try { db.rollback(); } catch (SQLException ignored) {} getLogger().warning("Transaction failed: " + e.getMessage()); return false; }
        finally { try { db.setAutoCommit(true); } catch (SQLException ignored) {} }
    }
    public boolean depositCash(OfflinePlayer p, double amount, String note) { ensureAccount(p); return amount > 0 && Double.isFinite(amount) && change(p.getUniqueId(), "cash", amount, "CASH_CREDIT", note); }
    public boolean withdrawCash(OfflinePlayer p, double amount, String note) { ensureAccount(p); return amount > 0 && Double.isFinite(amount) && change(p.getUniqueId(), "cash", -amount, "CASH_DEBIT", note); }

    /**
     * Idempotent external credit used when importing balances from a legacy plugin.
     * The external operation marker, account update and ledger entry commit atomically.
     */
    public synchronized boolean depositCashOnce(OfflinePlayer p, double amount, String note, String externalId) {
        if (p == null || externalId == null || externalId.isBlank() || !Double.isFinite(amount) || amount <= 0) return false;
        ensureAccount(p);
        UUID id = p.getUniqueId();
        try {
            db.setAutoCommit(false);
            try (PreparedStatement q = db.prepareStatement("SELECT 1 FROM external_operations WHERE external_id=?")) {
                q.setString(1, externalId);
                try (ResultSet rs = q.executeQuery()) {
                    if (rs.next()) { db.rollback(); return true; }
                }
            }
            try (PreparedStatement marker = db.prepareStatement("INSERT INTO external_operations(external_id,created_at) VALUES(?,?)")) {
                marker.setString(1, externalId);
                marker.setLong(2, System.currentTimeMillis());
                marker.executeUpdate();
            }
            double before;
            try (PreparedStatement q = db.prepareStatement("SELECT cash FROM accounts WHERE uuid=?")) {
                q.setString(1, id.toString());
                try (ResultSet rs = q.executeQuery()) {
                    if (!rs.next()) { db.rollback(); return false; }
                    before = rs.getDouble(1);
                }
            }
            double after = before + amount;
            if (!Double.isFinite(after)) { db.rollback(); return false; }
            try (PreparedStatement u = db.prepareStatement("UPDATE accounts SET cash=? WHERE uuid=?")) {
                u.setDouble(1, after);
                u.setString(2, id.toString());
                u.executeUpdate();
            }
            try (PreparedStatement t = db.prepareStatement("INSERT INTO transactions(uuid,type,amount,balance_after,note,created_at) VALUES(?,?,?,?,?,?)")) {
                t.setString(1, id.toString());
                t.setString(2, "LEGACY_IMPORT");
                t.setDouble(3, amount);
                t.setDouble(4, after);
                t.setString(5, note);
                t.setLong(6, System.currentTimeMillis());
                t.executeUpdate();
            }
            db.commit();
            return true;
        } catch (SQLException e) {
            try { db.rollback(); } catch (SQLException ignored) {}
            getLogger().warning("Idempotent external credit failed: " + e.getMessage());
            return false;
        } finally {
            try { db.setAutoCommit(true); } catch (SQLException ignored) {}
        }
    }
    public boolean depositBank(OfflinePlayer p, double amount, String note) { ensureAccount(p); return amount > 0 && change(p.getUniqueId(), "bank", amount, "BANK_CREDIT", note); }
    public boolean withdrawBank(OfflinePlayer p, double amount, String note) { ensureAccount(p); return amount > 0 && change(p.getUniqueId(), "bank", -amount, "BANK_DEBIT", note); }

    private synchronized boolean moveFunds(OfflinePlayer player, String from, String to, double amount, double fee, String note) {
        if ((!from.equals("cash") && !from.equals("bank")) || (!to.equals("cash") && !to.equals("bank")) || from.equals(to)
                || !Double.isFinite(amount) || !Double.isFinite(fee) || amount <= 0 || fee < 0 || fee >= amount) return false;
        ensureAccount(player);
        try {
            db.setAutoCommit(false);
            double source;
            try (PreparedStatement q = db.prepareStatement("SELECT " + from + " FROM accounts WHERE uuid=?")) {
                q.setString(1, player.getUniqueId().toString());
                try (ResultSet rs = q.executeQuery()) { if (!rs.next()) { db.rollback(); return false; } source = rs.getDouble(1); }
            }
            if (source + 0.0000001 < amount) { db.rollback(); return false; }
            double target = balanceInsideTransaction(player.getUniqueId(), to);
            try (PreparedStatement u = db.prepareStatement("UPDATE accounts SET " + from + "=?, " + to + "=? WHERE uuid=?")) {
                u.setDouble(1, source - amount); u.setDouble(2, target + amount - fee); u.setString(3, player.getUniqueId().toString()); u.executeUpdate();
            }
            logInsideTransaction(player.getUniqueId(), from.equals("cash") ? "CASH_TO_BANK" : "BANK_TO_CASH", -amount, source - amount, note);
            logInsideTransaction(player.getUniqueId(), to.equals("cash") ? "CASH_FROM_BANK" : "BANK_FROM_CASH", amount - fee, target + amount - fee, note);
            db.commit(); return true;
        } catch (SQLException ex) { try { db.rollback(); } catch (SQLException ignored) {} getLogger().warning("Account transfer failed: " + ex.getMessage()); return false; }
        finally { try { db.setAutoCommit(true); } catch (SQLException ignored) {} }
    }
    private double balanceInsideTransaction(UUID id, String column) throws SQLException {
        try (PreparedStatement q = db.prepareStatement("SELECT " + column + " FROM accounts WHERE uuid=?")) {
            q.setString(1,id.toString()); try(ResultSet rs=q.executeQuery()){return rs.next()?rs.getDouble(1):0;}
        }
    }
    private void logInsideTransaction(UUID id, String type, double amount, double after, String note) throws SQLException {
        try (PreparedStatement t=db.prepareStatement("INSERT INTO transactions(uuid,type,amount,balance_after,note,created_at) VALUES(?,?,?,?,?,?)")) {
            t.setString(1,id.toString());t.setString(2,type);t.setDouble(3,amount);t.setDouble(4,after);t.setString(5,note);t.setLong(6,System.currentTimeMillis());t.executeUpdate();
        }
    }
    private synchronized boolean transferCash(Player from, Player to, double amount, double fee) {
        if (!Double.isFinite(amount) || !Double.isFinite(fee) || amount <= 0 || fee < 0 || fee >= amount) return false;
        ensureAccount(from); ensureAccount(to);
        try {
            db.setAutoCommit(false);
            double source=balanceInsideTransaction(from.getUniqueId(),"cash");
            double target=balanceInsideTransaction(to.getUniqueId(),"cash");
            if(source+0.0000001<amount){db.rollback();return false;}
            try(PreparedStatement u=db.prepareStatement("UPDATE accounts SET cash=? WHERE uuid=?")){
                u.setDouble(1,source-amount);u.setString(2,from.getUniqueId().toString());u.executeUpdate();
                u.setDouble(1,target+amount-fee);u.setString(2,to.getUniqueId().toString());u.executeUpdate();
            }
            logInsideTransaction(from.getUniqueId(),"PAY_SENT",-amount,source-amount,"To "+to.getName());
            logInsideTransaction(to.getUniqueId(),"PAY_RECEIVED",amount-fee,target+amount-fee,"From "+from.getName());
            db.commit();return true;
        } catch(SQLException ex){try{db.rollback();}catch(SQLException ignored){}getLogger().warning("Payment failed: "+ex.getMessage());return false;}
        finally{try{db.setAutoCommit(true);}catch(SQLException ignored){}}
    }
    private String money(double n) { return String.format(Locale.US, "%,.2f", n).replaceAll("\\.00$", ""); }
    private String symbol() { return getConfig().getString("settings.currency-symbol", "⛃"); }
    private void msg(CommandSender s, String m) { s.sendMessage(MM.deserialize("<gradient:#66e6a3:#79c9ff>[EconomySMP]</gradient> <gray>" + m + "</gray>")); }
    private boolean admin(CommandSender s) { if (s.isOp() || s.hasPermission("economysmp.admin")) return true; msg(s, "<red>Недостаточно прав."); return false; }
    private boolean allowedWorld(Player p) {
        if (p.hasPermission("economysmp.bypass.world") || !getConfig().getBoolean("settings.world-whitelist-enabled", false)) return true;
        return getConfig().getStringList("settings.allowed-worlds").contains(p.getWorld().getName());
    }
    private double amount(String raw) { try { double d = Double.parseDouble(raw.replace(",", ".")); return Double.isFinite(d) && d > 0 ? d : -1; } catch (Exception e) { return -1; } }
    private double nonNegativeAmount(String raw) { try { double d=Double.parseDouble(raw.replace(",", ".")); return Double.isFinite(d)&&d>=0?d:-1; } catch(Exception e){return -1;} }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] a) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("balance")) {
            if (!(sender instanceof Player p)) { msg(sender, "Эта команда доступна игроку."); return true; }
            msg(p, "Наличные: <gold>" + money(getCash(p)) + " " + symbol() + "</gold>  Банк: <aqua>" + money(getBank(p)) + " " + symbol() + "</aqua>"); return true;
        }
        if (cmd.equals("bank")) {
            if (!(sender instanceof Player p)) { msg(sender, "Только игрок может пользоваться банком."); return true; }
            if (a.length == 0) { msg(p, "Наличные: <gold>" + money(getCash(p)) + "</gold> | Банк: <aqua>" + money(getBank(p)) + "</aqua>. /bank deposit|withdraw <сумма>"); return true; }
            if (a.length != 2) { msg(p, "Использование: /bank deposit|withdraw <сумма>"); return true; }
            double n = amount(a[1]); if (n <= 0) { msg(p, "Укажи корректную сумму."); return true; }
            boolean dep = a[0].equalsIgnoreCase("deposit");
            if (!dep && !a[0].equalsIgnoreCase("withdraw")) { msg(p, "Доступно: deposit, withdraw."); return true; }
            double tax = getConfig().getDouble(dep ? "settings.bank-deposit-tax-percent" : "settings.bank-withdraw-tax-percent", 0);
            tax = Math.max(0, Math.min(100, tax)); double fee = n * tax / 100.0;
            boolean ok = dep ? moveFunds(p, "cash", "bank", n, fee, "Bank deposit") : moveFunds(p, "bank", "cash", n, fee, "Bank withdrawal");
            if (ok) msg(p, (dep ? "Внесено в банк: <aqua>" : "Снято из банка: <gold>") + money(n-fee) + " " + symbol() + "</gold> <gray>(комиссия " + money(fee) + ")"); else msg(p, "Недостаточно средств.");
            return true;
        }
        if (cmd.equals("pay")) {
            if (!(sender instanceof Player p)) return true;
            if (a.length != 2) { msg(p, "Использование: /pay <игрок> <сумма>"); return true; }
            Player target = Bukkit.getPlayerExact(a[0]); double n = amount(a[1]);
            if (target == null || target.equals(p) || n < getConfig().getDouble("settings.pay-minimum", 1) || n > getConfig().getDouble("settings.pay-maximum", 1000000)) { msg(p, "Игрок или сумма указаны неверно."); return true; }
            if (!payEnabled(target.getUniqueId())) { msg(p, "Игрок отключил входящие переводы."); return true; }
            long now = System.currentTimeMillis(), cd = getConfig().getLong("settings.pay-cooldown-seconds", 2) * 1000;
            if (now - payCooldown.getOrDefault(p.getUniqueId(), 0L) < cd) { msg(p, "Подожди перед следующим переводом."); return true; }
            double fee = n * Math.max(0, Math.min(100, getConfig().getDouble("settings.pay-tax-percent", 0))) / 100;
            if (getCash(p) < n) { msg(p, "Недостаточно наличных."); return true; }
            if (transferCash(p, target, n, fee)) {
                payCooldown.put(p.getUniqueId(), now); msg(p, "Переведено <gold>" + money(n-fee) + " " + symbol() + "</gold> игроку " + target.getName() + ".");
                msg(target, "Получено <gold>" + money(n-fee) + " " + symbol() + "</gold> от " + p.getName() + ".");
            } else msg(p, "Перевод не выполнен. Обратись к администратору.");
            return true;
        }
        if (cmd.equals("paytoggle")) {
            if (!(sender instanceof Player p)) return true;
            boolean enabled = !payEnabled(p.getUniqueId());
            try (PreparedStatement q = db.prepareStatement("UPDATE accounts SET pay_enabled=? WHERE uuid=?")) { q.setInt(1, enabled?1:0); q.setString(2,p.getUniqueId().toString()); q.executeUpdate(); } catch(SQLException ignored){}
            msg(p, enabled ? "Входящие переводы включены." : "Входящие переводы отключены."); return true;
        }
        if (cmd.equals("baltop")) { showTop(sender); return true; }
        if (cmd.equals("shop") || cmd.equals("npcshop")) {
            Player target;
            String type;
            if (sender instanceof Player p) { target=p; if (a.length != 1) { msg(sender,"Использование: /shop <farmer|fisherman|miner|hunter|all>"); return true; } type=a[0]; }
            else { if (a.length != 2 || Bukkit.getPlayerExact(a[0]) == null) { msg(sender,"Из консоли: shop <игрок> <тип>"); return true; } target=Bukkit.getPlayerExact(a[0]); type=a[1]; }
            openShop(target,type); return true;
        }
        if (cmd.equals("money") || cmd.equals("esmp")) return moneyCommand(sender,a);
        return false;
    }

    private boolean payEnabled(UUID id) {
        try(PreparedStatement q=db.prepareStatement("SELECT pay_enabled FROM accounts WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){return !r.next() || r.getInt(1)==1;}}catch(SQLException e){return true;}
    }
    private void showTop(CommandSender sender) {
        try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT name,cash FROM accounts ORDER BY cash DESC LIMIT "+Math.max(1,Math.min(50,getConfig().getInt("settings.baltop-size",10))))) {
            msg(sender,"<gold>Топ игроков по наличным:</gold>"); int i=1; while(r.next()) msg(sender,"<yellow>"+(i++)+".</yellow> "+r.getString(1)+" <gold>"+money(r.getDouble(2))+" "+symbol()+"</gold>");
        }catch(SQLException e){msg(sender,"Не удалось получить рейтинг.");}
    }
    private boolean moneyCommand(CommandSender s,String[] a) {
        if(a.length==0 || a[0].equalsIgnoreCase("help")) { msg(s,"Команды: /balance, /bank, /pay, /paytoggle, /baltop, /money history. Админ: give/take/set, bank give/take/set, reset, reload, info."); return true; }
        if(a[0].equalsIgnoreCase("reload")) { if(!admin(s))return true; reloadConfig(); shops=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(shopsFile); msg(s,"Конфигурация перезагружена.");return true; }
        if(a[0].equalsIgnoreCase("history")) {
            if(!(s instanceof Player p)){msg(s,"История доступна игроку.");return true;}
            try(PreparedStatement q=db.prepareStatement("SELECT type,amount,note,created_at FROM transactions WHERE uuid=? ORDER BY id DESC LIMIT ?")) {
                q.setString(1,p.getUniqueId().toString());q.setInt(2,Math.max(1,getConfig().getInt("settings.history-size",10)));
                try(ResultSet r=q.executeQuery()){msg(p,"<gold>Последние операции:</gold>");while(r.next())msg(p,"<gray>"+java.time.Instant.ofEpochMilli(r.getLong(4)).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm"))+" "+r.getString(1)+" "+money(r.getDouble(2))+" — "+(r.getString(3)==null?"":r.getString(3)));}}
            catch(SQLException e){msg(s,"История недоступна.");}return true;
        }
        if(a.length==2 && a[0].equalsIgnoreCase("info") && admin(s)) { OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);ensureAccount(t);msg(s,t.getName()+": наличные "+money(getCash(t))+", банк "+money(getBank(t)));return true; }
        if(!admin(s))return true;
        if(a.length==2 && a[0].equalsIgnoreCase("reset")) { OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);ensureAccount(t);try(PreparedStatement q=db.prepareStatement("UPDATE accounts SET cash=0,bank=0 WHERE uuid=?")){q.setString(1,t.getUniqueId().toString());q.executeUpdate();msg(s,"Счета "+t.getName()+" обнулены.");}catch(SQLException e){msg(s,"Ошибка БД.");}return true; }
        if(a.length==2 && a[0].equalsIgnoreCase("reload")) { reloadConfig();shops=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(shopsFile);msg(s,"Перезагружено.");return true; }
        boolean bank=a.length==4 && a[0].equalsIgnoreCase("bank");
        int off=bank?1:0;
        if(a.length==3+off) {
            String action=a[off].toLowerCase(Locale.ROOT);OfflinePlayer t=Bukkit.getOfflinePlayer(a[off+1]);double n=nonNegativeAmount(a[off+2]);if(n<0){msg(s,"Некорректная сумма.");return true;}ensureAccount(t);
            String acc=bank?"bank":"cash";double old=balance(t.getUniqueId(),acc);double delta=switch(action){case "give"->n;case "take"->-n;case "set"->n-old;default->Double.NaN;};
            if(!Double.isFinite(delta)){msg(s,"Использование: /money [bank] give|take|set <игрок> <сумма>");return true;}
            if(change(t.getUniqueId(),acc,delta,"ADMIN_"+action.toUpperCase(Locale.ROOT),s.getName()))msg(s,"Готово. Новый баланс: "+money(balance(t.getUniqueId(),acc)));else msg(s,"Операция отклонена.");return true;
        }
        msg(s,"Использование: /money give|take|set <игрок> <сумма> | /money bank give|take|set <игрок> <сумма> | reset <игрок> | reload | info <игрок>");return true;
    }

    private void openShop(Player p,String type) {
        if(!p.hasPermission("economysmp.shop") || !allowedWorld(p)){msg(p,"Магазин недоступен в этом мире.");return;}
        ConfigurationSection section=shops.getConfigurationSection("shops."+type.toLowerCase(Locale.ROOT));
        if(section==null){msg(p,"Неизвестный магазин.");return;}
        int size=Math.max(9,Math.min(54,shops.getInt("gui.size",54)));size=(size+8)/9*9;
        String rawTitle=section.getString("title","Магазин");
        ShopHolder holder=new ShopHolder(type); Inventory inv=Bukkit.createInventory(holder,size,MM.deserialize(rawTitle)); holder.setInventory(inv);
        Material filler=Material.matchMaterial(shops.getString("gui.filler","BLACK_STAINED_GLASS_PANE"));
        if(filler!=null)for(int i=0;i<size;i++)inv.setItem(i,new ItemStack(filler));
        ConfigurationSection items=section.getConfigurationSection("items");if(items==null)return;
        int slot=0;
        for(String key:items.getKeys(false)) {
            Material mat=Material.matchMaterial(key);double price=items.getDouble(key,-1);
            if(mat==null||!mat.isItem()||price<=0)continue;
            if(slot>=size)break;
            ItemStack item=new ItemStack(mat);ItemMeta meta=item.getItemMeta();
            String itemName=mat.name().toLowerCase(Locale.ROOT).replace('_',' ');
            meta.displayName(MM.deserialize(shops.getString("gui.item-name","<gold>{item}</gold>").replace("{item}",itemName)));
            List<Component> lore=new ArrayList<>();
            for(String line:shops.getStringList("gui.item-lore")) lore.add(MM.deserialize(line.replace("{item}",itemName).replace("{price}",money(price))));
            meta.lore(lore);item.setItemMeta(meta);inv.setItem(slot++,item);
        }
        p.openInventory(inv);
    }
    @EventHandler public void onShopClick(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof ShopHolder holder))return;
        e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||e.getClickedInventory()!=e.getView().getTopInventory())return;
        ItemStack clicked=e.getCurrentItem();if(clicked==null||clicked.getType().isAir())return;
        ConfigurationSection items=shops.getConfigurationSection("shops."+holder.type+".items");if(items==null)return;
        String key=clicked.getType().name();if(!items.contains(key))return;
        double price=items.getDouble(key);int requested=e.isShiftClick()?Integer.MAX_VALUE:(e.isRightClick()?16:1);
        int owned=0;for(ItemStack stack:p.getInventory().getStorageContents())if(stack!=null&&stack.getType()==clicked.getType())owned+=stack.getAmount();
        int count=Math.min(owned,requested);if(count<=0){msg(p,"У тебя нет этого ресурса.");return;}
        long now=System.currentTimeMillis(); PendingSale pending=pendingSales.get(p.getUniqueId());
        if(pending==null || pending.material()!=clicked.getType() || pending.amount()!=count || now-pending.createdAt()>10000L) {
            pendingSales.put(p.getUniqueId(),new PendingSale(clicked.getType(),count,now));
            msg(p,"Подтверди продажу: нажми на этот предмет ещё раз в течение 10 секунд. Количество: "+count+".");
            return;
        }
        pendingSales.remove(p.getUniqueId());
        removeItems(p,clicked.getType(),count);
        double total=price*count;
        if(!depositCash(p,total,"Resource vendor: "+holder.type+" x"+count)){p.getInventory().addItem(new ItemStack(clicked.getType(),count));msg(p,"Продажа не прошла, предметы возвращены.");return;}
        msg(p,"Продано "+count+" × "+key+" за <gold>"+money(total)+" "+symbol()+"</gold>.");
    }
    @EventHandler public void onClose(InventoryCloseEvent e) { }
    private void removeItems(Player p,Material type,int count) {
        ItemStack[] contents=p.getInventory().getStorageContents();int left=count;
        for(int i=0;i<contents.length&&left>0;i++){ItemStack st=contents[i];if(st==null||st.getType()!=type)continue;int take=Math.min(left,st.getAmount());st.setAmount(st.getAmount()-take);left-=take;if(st.getAmount()<=0)contents[i]=null;}
        p.getInventory().setStorageContents(contents);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onBlockBreak(BlockBreakEvent e) {
        Player p=e.getPlayer();if(!allowedWorld(p))return;Block b=e.getBlock();Material m=b.getType();
        if(getConfig().getBoolean("anti-abuse.mining.enabled",true)&&getConfig().contains("anti-abuse.mining.rewards."+m.name())) rewardBlock(p,b,"anti-abuse.mining.rewards."+m.name());
        if(getConfig().getBoolean("anti-abuse.farming.enabled",true)&&b.getBlockData() instanceof Ageable age&&age.getAge()==age.getMaximumAge()) {
            String crop=m.name();String path="anti-abuse.farming.rewards."+crop;
            if(getConfig().contains(path)) rewardBlock(p,b,path);
        }
    }
    private void rewardBlock(Player p,Block b,String path) {
        if(getConfig().getBoolean("anti-abuse.enabled",true)) {
            String k=p.getUniqueId()+":"+b.getWorld().getName()+":"+b.getX()+":"+b.getY()+":"+b.getZ();long now=System.currentTimeMillis();
            if(now-blockRewardCooldown.getOrDefault(k,0L)<30000)return;blockRewardCooldown.put(k,now);
        }
        double n=getConfig().getDouble(path,0);if(n>0)depositCash(p,n,"Resource reward");
    }
    @EventHandler public void onFish(PlayerFishEvent e) {
        if(e.getState()!=PlayerFishEvent.State.CAUGHT_FISH||!(e.getCaught() instanceof org.bukkit.entity.Item item)||!allowedWorld(e.getPlayer()))return;
        Material m=item.getItemStack().getType();String path="anti-abuse.fishing.rewards."+m.name();
        if(getConfig().getBoolean("anti-abuse.fishing.enabled",true)&&getConfig().getDouble(path,0)>0)depositCash(e.getPlayer(),getConfig().getDouble(path),"Fishing reward");
    }
    @EventHandler public void onEntityDeath(EntityDeathEvent e) {
        Player killer=e.getEntity().getKiller();if(killer==null||!allowedWorld(killer))return;Entity victim=e.getEntity();
        if(victim instanceof Player dead) {
            if(!getConfig().getBoolean("anti-abuse.pvp.enabled",true)||dead.equals(killer))return;
            if(getConfig().getBoolean("anti-abuse.pvp.same-ip-check",false)
                    && killer.getAddress()!=null && dead.getAddress()!=null
                    && killer.getAddress().getAddress().equals(dead.getAddress().getAddress()))return;
            long now=System.currentTimeMillis(),cd=getConfig().getLong("anti-abuse.pvp.cooldown-seconds",1800)*1000;
            String pair=killer.getUniqueId()+":"+dead.getUniqueId();
            if(getConfig().getBoolean("anti-abuse.enabled",true)&&now-killCooldown.getOrDefault(pair,0L)<cd)return;
            killCooldown.put(pair,now);double reward=getConfig().getDouble("anti-abuse.pvp.reward",25);
            if(reward>0){depositCash(killer,reward,"PvP kill reward");msg(killer,"Награда за PvP: <gold>"+money(reward)+" "+symbol()+"</gold>.");}
            return;
        }
        String path="anti-abuse.mob.rewards."+victim.getType().name();
        if(getConfig().getBoolean("anti-abuse.mob.enabled",true)&&getConfig().getDouble(path,0)>0)depositCash(killer,getConfig().getDouble(path),"Mob kill: "+victim.getType().name());
    }
    private record PendingSale(Material material,int amount,long createdAt) { }
    private static final class ShopHolder implements InventoryHolder {
        private final String type; private Inventory inventory; ShopHolder(String type){this.type=type;}
        void setInventory(Inventory inventory){this.inventory=inventory;}
        @Override public Inventory getInventory(){return inventory;}
    }
}