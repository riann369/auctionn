/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.GameMode
 *  org.bukkit.Material
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.file.FileConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.permissions.PermissionAttachmentInfo
 */
package dev.acauction.auction;

import dev.acauction.AuctionPlugin;
import dev.acauction.auction.Category;
import dev.acauction.auction.Items;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.currency.CurrencyType;
import dev.acauction.model.Listing;
import dev.acauction.model.StoredItem;
import dev.acauction.storage.Database;
import dev.acauction.text.Messages;
import dev.acauction.text.TextFormatter;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachmentInfo;

public final class AuctionService {
    private final AuctionPlugin plugin;
    private final Map<Long, Listing> listings = new ConcurrentHashMap<Long, Listing>();
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    public AuctionService(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        List<RawListing> raw = this.plugin.database().<List<RawListing>>submit(c -> {
            ArrayList<RawListing> rows = new ArrayList<RawListing>();
            try (Statement statement = c.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT id, seller, seller_name, item, currency, price, created, expires FROM ac_listings");){
                while (rs.next()) {
                    rows.add(new RawListing(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBytes(4), rs.getString(5), rs.getDouble(6), rs.getLong(7), rs.getLong(8)));
                }
            }
            return rows;
        }).join();
        for (RawListing row : raw) {
            try {
                CurrencyType type = CurrencyType.valueOf(row.currency());
                this.listings.put(row.id(), this.listing(row.id(), UUID.fromString(row.seller()), row.sellerName(), Items.read(row.item()), type, row.price(), row.created(), row.expires()));
            }
            catch (RuntimeException e) {
                this.plugin.getLogger().log(Level.WARNING, "\u041f\u0440\u043e\u043f\u0443\u0449\u0435\u043d \u043f\u043e\u0432\u0440\u0435\u0436\u0434\u0451\u043d\u043d\u044b\u0439 \u043b\u043e\u0442 #" + row.id(), e);
            }
        }
    }

    private Listing listing(long id, UUID seller, String name, ItemStack item, CurrencyType currency, double price, long created, long expires) {
        return new Listing(id, seller, name, item, currency, price, created, expires, Items.searchText(item), Category.of(item.getType()));
    }

    public Collection<Listing> all() {
        return this.listings.values();
    }

    public Listing get(long id) {
        return this.listings.get(id);
    }

    public List<Listing> byOwner(UUID owner) {
        return this.listings.values().stream().filter(l -> l.seller().equals(owner)).sorted(Comparator.comparingLong(Listing::created).reversed()).toList();
    }

    public int countOf(UUID owner) {
        int count = 0;
        for (Listing lot : this.listings.values()) {
            if (!lot.seller().equals(owner)) continue;
            ++count;
        }
        return count;
    }

    public int limit(Player player) {
        int limit = this.plugin.getConfig().getInt("auction.default-limit", 5);
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String permission = info.getPermission().toLowerCase(Locale.ROOT);
            if (permission.equals("ac.limit.unlimited")) {
                return Integer.MAX_VALUE;
            }
            if (!permission.startsWith("ac.limit.")) continue;
            try {
                limit = Math.max(limit, Integer.parseInt(permission.substring(9)));
            }
            catch (NumberFormatException numberFormatException) {}
        }
        return limit;
    }

    public String limitText(Player player) {
        int limit = this.limit(player);
        return limit == Integer.MAX_VALUE ? "\u221e" : String.valueOf(limit);
    }

    private static boolean listed(List<String> values, String name) {
        for (String value : values) {
            if (!value.equalsIgnoreCase(name)) continue;
            return true;
        }
        return false;
    }

    private static String safe(String value) {
        return TextFormatter.sanitize(value);
    }

    public void sell(Player player, double rawPrice, CurrencyType type) {
        double price;
        Messages m = this.plugin.messages();
        CurrencyManager cm = this.plugin.currencies();
        FileConfiguration cfg = this.plugin.getConfig();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            m.send((CommandSender)player, "hold-item", new Object[0]);
            return;
        }
        if (player.getGameMode() == GameMode.CREATIVE && !cfg.getBoolean("auction.allow-creative", false)) {
            m.send((CommandSender)player, "creative", new Object[0]);
            return;
        }
        Material material = hand.getType();
        if (AuctionService.listed(cfg.getStringList("auction.blocked-materials"), material.name())) {
            m.send((CommandSender)player, "blocked-item", new Object[0]);
            return;
        }
        if (!cm.available(type)) {
            m.send((CommandSender)player, "currency-unavailable", new Object[0]);
            return;
        }
        String base = "currencies." + type.key();
        if (type == CurrencyType.DONATE && (AuctionService.listed(cfg.getStringList(base + ".blocked-materials"), material.name()) || AuctionService.listed(cfg.getStringList(base + ".blocked-categories"), Category.of(material).name()))) {
            m.send((CommandSender)player, "donate-blocked", new Object[0]);
            return;
        }
        double min = cfg.getDouble(base + ".min-price", 1.0);
        double max = cfg.getDouble(base + ".max-price", 1.0E9);
        double d = price = Double.isFinite(rawPrice) ? cm.round(type, rawPrice) : -1.0;
        if (price < min || price > max) {
            m.send((CommandSender)player, "bad-price", "min", cm.format(type, min), "max", cm.format(type, max));
            return;
        }
        UUID uuid = player.getUniqueId();
        if (this.countOf(uuid) >= this.limit(player)) {
            m.send((CommandSender)player, "limit", "limit", this.limitText(player));
            return;
        }
        if (!this.busy.add(uuid)) {
            return;
        }
        ItemStack item = hand.clone();
        player.getInventory().setItemInMainHand(null);
        byte[] bytes = Items.bytes(item);
        long created = System.currentTimeMillis();
        long expires = created + (long)(cfg.getDouble("auction.duration-hours", 48.0) * 3600000.0);
        String sellerName = player.getName();
        this.plugin.database().submit(c -> Database.insert(c, "INSERT INTO ac_listings (seller, seller_name, item, currency, price, created, expires) VALUES (?,?,?,?,?,?,?)", uuid.toString(), sellerName, bytes, type.name(), price, created, expires)).whenComplete((id, error) -> this.plugin.sync(() -> {
            this.busy.remove(uuid);
            if (error != null) {
                this.deliver(uuid, item);
                m.send((CommandSender)player, "error", new Object[0]);
                return;
            }
            this.listings.put((Long)id, this.listing((long)id, uuid, sellerName, item.clone(), type, price, created, expires));
            m.send((CommandSender)player, "listed", "id", id, "item", AuctionService.safe(Items.name(item)), "amount", item.getAmount(), "price", cm.format(type, price));
            m.sound(player, "success");
        }));
    }

    public boolean buy(Player buyer, long id, Runnable done) {
        Messages m = this.plugin.messages();
        CurrencyManager cm = this.plugin.currencies();
        UUID buyerId = buyer.getUniqueId();
        Listing lot = this.listings.get(id);
        if (lot == null || lot.expired()) {
            m.send((CommandSender)buyer, "gone", new Object[0]);
            return false;
        }
        if (lot.seller().equals(buyerId)) {
            m.send((CommandSender)buyer, "own-lot", new Object[0]);
            return false;
        }
        CurrencyType type = lot.currency();
        if (!cm.available(type)) {
            m.send((CommandSender)buyer, "currency-unavailable", new Object[0]);
            return false;
        }
        if (cm.balance(type, (OfflinePlayer)buyer) < lot.price()) {
            m.send((CommandSender)buyer, "not-enough", new Object[0]);
            return false;
        }
        if (!Items.canFit(buyer, List.of(lot.item()))) {
            m.send((CommandSender)buyer, "inventory-full", new Object[0]);
            return false;
        }
        if (!this.busy.add(buyerId)) {
            return false;
        }
        if (!this.listings.remove(id, lot)) {
            this.busy.remove(buyerId);
            m.send((CommandSender)buyer, "gone", new Object[0]);
            return false;
        }
        if (!cm.withdraw(type, (OfflinePlayer)buyer, lot.price())) {
            this.listings.put(id, lot);
            this.busy.remove(buyerId);
            m.send((CommandSender)buyer, "not-enough", new Object[0]);
            return false;
        }
        double commission = Math.max(0.0, Math.min(100.0, this.plugin.getConfig().getDouble("currencies." + type.key() + ".commission-percent", 0.0)));
        double income = cm.round(type, lot.price() * (100.0 - commission) / 100.0);
        boolean sellerOnline = Bukkit.getPlayer((UUID)lot.seller()) != null;
        String itemName = Items.name(lot.item());
        String buyerName = buyer.getName();
        long now = System.currentTimeMillis();
        this.plugin.database().submit(c -> {
            if (Database.update(c, "DELETE FROM ac_listings WHERE id = ?", id) != 1) {
                return false;
            }
            Database.insert(c, "INSERT INTO ac_sales (seller, buyer_name, item_name, currency, price, income, created, notified) VALUES (?,?,?,?,?,?,?,?)", lot.seller().toString(), buyerName, itemName, type.name(), lot.price(), income, now, sellerOnline ? 1 : 0);
            return true;
        }).whenComplete((ok, error) -> this.plugin.sync(() -> {
            Player seller;
            this.busy.remove(buyerId);
            if (error != null || !Boolean.TRUE.equals(ok)) {
                cm.deposit(type, (OfflinePlayer)buyer, lot.price());
                if (error != null) {
                    this.listings.put(id, lot);
                    if (buyer.isOnline()) {
                        m.send((CommandSender)buyer, "error", new Object[0]);
                    }
                } else if (buyer.isOnline()) {
                    m.send((CommandSender)buyer, "gone", new Object[0]);
                }
                if (done != null) {
                    done.run();
                }
                return;
            }
            if (!cm.deposit(type, Bukkit.getOfflinePlayer((UUID)lot.seller()), income)) {
                this.plugin.getLogger().severe("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0432\u044b\u043f\u043b\u0430\u0442\u0438\u0442\u044c " + income + " " + String.valueOf((Object)type) + " \u043f\u0440\u043e\u0434\u0430\u0432\u0446\u0443 " + lot.sellerName() + " \u0437\u0430 \u043b\u043e\u0442 #" + id + " \u2014 \u0432\u044b\u043f\u043b\u0430\u0442\u0438\u0442\u0435 \u0432\u0440\u0443\u0447\u043d\u0443\u044e");
            }
            this.deliver(buyerId, lot.item());
            if (buyer.isOnline()) {
                m.send((CommandSender)buyer, "bought", "item", AuctionService.safe(itemName), "amount", lot.item().getAmount(), "price", cm.format(type, lot.price()));
                m.sound(buyer, "success");
            }
            if ((seller = Bukkit.getPlayer((UUID)lot.seller())) != null) {
                m.send((CommandSender)seller, "sold", "buyer", AuctionService.safe(buyerName), "item", AuctionService.safe(itemName), "income", cm.format(type, income));
                m.sound(seller, "sold");
            }
            if (done != null) {
                done.run();
            }
        }));
        return true;
    }

    public boolean cancel(Player player, long id, Runnable done) {
        Messages m = this.plugin.messages();
        UUID uuid = player.getUniqueId();
        Listing lot = this.listings.get(id);
        if (lot == null) {
            m.send((CommandSender)player, "gone", new Object[0]);
            return false;
        }
        if (!lot.seller().equals(uuid)) {
            m.send((CommandSender)player, "no-permission", new Object[0]);
            return false;
        }
        if (!this.busy.add(uuid)) {
            return false;
        }
        if (!this.listings.remove(id, lot)) {
            this.busy.remove(uuid);
            m.send((CommandSender)player, "gone", new Object[0]);
            return false;
        }
        this.plugin.database().submit(c -> Database.update(c, "DELETE FROM ac_listings WHERE id = ?", id) == 1).whenComplete((ok, error) -> this.plugin.sync(() -> {
            this.busy.remove(uuid);
            if (error != null) {
                this.listings.put(id, lot);
                m.send((CommandSender)player, "error", new Object[0]);
            } else if (!Boolean.TRUE.equals(ok)) {
                m.send((CommandSender)player, "gone", new Object[0]);
            } else {
                this.deliver(uuid, lot.item());
                m.send((CommandSender)player, "cancelled", new Object[0]);
                m.sound(player, "success");
            }
            if (done != null) {
                done.run();
            }
        }));
        return true;
    }

    public void deliver(UUID owner, ItemStack item) {
        Player online = Bukkit.getPlayer((UUID)owner);
        if (online == null || !online.isOnline()) {
            this.store(owner, item);
            return;
        }
        Map<Integer, ItemStack> leftover = online.getInventory().addItem(new ItemStack[]{item.clone()});
        for (ItemStack rest : leftover.values()) {
            this.store(owner, rest);
        }
        if (!leftover.isEmpty()) {
            this.plugin.messages().send((CommandSender)online, "inventory-full", new Object[0]);
        }
    }

    public void store(UUID owner, ItemStack item) {
        byte[] bytes = Items.bytes(item);
        long now = System.currentTimeMillis();
        String description = String.valueOf(item.getType()) + " x" + item.getAmount() + " \u0434\u043b\u044f " + String.valueOf(owner);
        this.plugin.database().submit(c -> Database.insert(c, "INSERT INTO ac_storage (owner, item, created) VALUES (?,?,?)", owner.toString(), bytes, now)).exceptionally(e -> {
            this.plugin.getLogger().log(Level.SEVERE, "\u041f\u041e\u0422\u0415\u0420\u042f\u041d \u041f\u0420\u0415\u0414\u041c\u0415\u0422: " + description, (Throwable)e);
            return null;
        });
    }

    public CompletableFuture<Boolean> moveToStorage(Listing lot) {
        if (!this.listings.remove(lot.id(), lot)) {
            return CompletableFuture.completedFuture(false);
        }
        byte[] bytes = Items.bytes(lot.item());
        long now = System.currentTimeMillis();
        return this.plugin.database().submit(c -> {
            if (Database.update(c, "DELETE FROM ac_listings WHERE id = ?", lot.id()) != 1) {
                return false;
            }
            Database.insert(c, "INSERT INTO ac_storage (owner, item, created) VALUES (?,?,?)", lot.seller().toString(), bytes, now);
            return true;
        }).handle((ok, error) -> {
            if (error != null) {
                this.listings.put(lot.id(), lot);
                return false;
            }
            return Boolean.TRUE.equals(ok);
        });
    }

    public CompletableFuture<List<StoredItem>> loadStorage(UUID owner, int limit) {
        CompletableFuture<List<StoredItem>> result = new CompletableFuture<List<StoredItem>>();
        this.plugin.database().submit(c -> {
            ArrayList<RawStored> rows = new ArrayList<RawStored>();
            try (PreparedStatement ps = Database.prepare(c, "SELECT id, item, created FROM ac_storage WHERE owner = ? ORDER BY id LIMIT ?", owner.toString(), limit);
                 ResultSet rs = ps.executeQuery();){
                while (rs.next()) {
                    rows.add(new RawStored(rs.getLong(1), owner, rs.getBytes(2), rs.getLong(3)));
                }
            }
            return rows;
        }).whenComplete((rows, error) -> {
            if (error != null) {
                result.completeExceptionally((Throwable)error);
                return;
            }
            this.plugin.sync(() -> {
                ArrayList<StoredItem> items = new ArrayList<StoredItem>();
                for (RawStored row : rows) {
                    try {
                        items.add(new StoredItem(row.id(), row.owner(), Items.read(row.item()), row.created()));
                    }
                    catch (RuntimeException e) {
                        this.plugin.getLogger().log(Level.WARNING, "\u041f\u043e\u0432\u0440\u0435\u0436\u0434\u0451\u043d\u043d\u044b\u0439 \u043f\u0440\u0435\u0434\u043c\u0435\u0442 \u0432 \u0445\u0440\u0430\u043d\u0438\u043b\u0438\u0449\u0435 #" + row.id(), e);
                    }
                }
                result.complete(items);
            });
        });
        return result;
    }

    public CompletableFuture<Integer> storageCount(UUID owner) {
        return this.plugin.database().submit(c -> {
            try (PreparedStatement ps = Database.prepare(c, "SELECT COUNT(*) FROM ac_storage WHERE owner = ?", owner.toString());){
                Integer n;
                block12: {
                    ResultSet rs = ps.executeQuery();
                    try {
                        n = rs.next() ? rs.getInt(1) : 0;
                        if (rs == null) break block12;
                    }
                    catch (Throwable t$) {
                        if (rs != null) {
                            try {
                                rs.close();
                            }
                            catch (Throwable x2) {
                                t$.addSuppressed(x2);
                            }
                        }
                        throw t$;
                    }
                    rs.close();
                }
                return n;
            }
        }).exceptionally(e -> 0);
    }

    public CompletableFuture<Boolean> claim(UUID owner, long id) {
        return this.plugin.database().submit(c -> Database.update(c, "DELETE FROM ac_storage WHERE id = ? AND owner = ?", id, owner.toString()) == 1).exceptionally(e -> false);
    }

    public CompletableFuture<Set<Long>> claimMany(UUID owner, Collection<Long> ids) {
        return this.plugin.database().<Set<Long>>submit(c -> {
            HashSet<Long> claimed = new HashSet<Long>();
            Iterator<Long> i$ = ids.iterator();
            while (i$.hasNext()) {
                long id = i$.next();
                if (Database.update(c, "DELETE FROM ac_storage WHERE id = ? AND owner = ?", id, owner.toString()) != 1) continue;
                claimed.add(id);
            }
            return claimed;
        }).exceptionally(e -> Set.of());
    }

    public CompletableFuture<Map<CurrencyType, Double>> earnings(UUID seller) {
        return this.plugin.database().submit(c -> {
            EnumMap<CurrencyType, Double> result = new EnumMap<CurrencyType, Double>(CurrencyType.class);
            try (PreparedStatement ps = Database.prepare(c, "SELECT currency, SUM(income) FROM ac_sales WHERE seller = ? GROUP BY currency", seller.toString());
                 ResultSet rs = ps.executeQuery();){
                while (rs.next()) {
                    Optional<CurrencyType> type = CurrencyType.parse(rs.getString(1));
                    if (!type.isPresent()) continue;
                    result.put(type.get(), rs.getDouble(2));
                }
            }
            return result;
        }).exceptionally(e -> new EnumMap(CurrencyType.class));
    }

    public void expireTick() {
        long now = System.currentTimeMillis();
        Messages m = this.plugin.messages();
        for (Listing lot : new ArrayList<Listing>(this.listings.values())) {
            if (lot.expires() > now) continue;
            this.moveToStorage(lot).thenAccept(ok -> {
                if (!ok.booleanValue()) {
                    return;
                }
                this.plugin.sync(() -> {
                    Player owner = Bukkit.getPlayer((UUID)lot.seller());
                    if (owner != null) {
                        m.send((CommandSender)owner, "expired", new Object[0]);
                    }
                });
            });
        }
    }

    public void notifyJoin(Player player) {
        UUID uuid = player.getUniqueId();
        ((CompletableFuture)this.plugin.database().submit(c -> {
            ArrayList<SaleLine> sales = new ArrayList<SaleLine>();
            long last = 0L;
            try (PreparedStatement ps = Database.prepare(c, "SELECT id, item_name, currency, income FROM ac_sales WHERE seller = ? AND notified = 0 ORDER BY id", uuid.toString());
                 ResultSet rs = ps.executeQuery();){
                while (rs.next()) {
                    last = rs.getLong(1);
                    Optional<CurrencyType> type = CurrencyType.parse(rs.getString(3));
                    if (!type.isPresent()) continue;
                    sales.add(new SaleLine(rs.getString(2), type.get(), rs.getDouble(4)));
                }
            }
            if (last > 0L) {
                Database.update(c, "UPDATE ac_sales SET notified = 1 WHERE seller = ? AND notified = 0 AND id <= ?", uuid.toString(), last);
            }
            int stored = 0;
            try (PreparedStatement ps = Database.prepare(c, "SELECT COUNT(*) FROM ac_storage WHERE owner = ?", uuid.toString());
                 ResultSet rs = ps.executeQuery();){
                if (rs.next()) {
                    stored = rs.getInt(1);
                }
            }
            return new JoinInfo(sales, stored);
        }).thenAccept(info -> this.plugin.sync(() -> {
            if (!player.isOnline()) {
                return;
            }
            Messages m = this.plugin.messages();
            CurrencyManager cm = this.plugin.currencies();
            if (!info.sales().isEmpty()) {
                m.send((CommandSender)player, "offline-summary", "count", info.sales().size());
                int shown = 0;
                for (SaleLine line : info.sales()) {
                    if (shown++ >= 10) break;
                    m.send((CommandSender)player, "offline-line", "item", AuctionService.safe(line.item()), "income", cm.format(line.currency(), line.income()));
                }
            }
            if (info.stored() > 0) {
                m.send((CommandSender)player, "storage-reminder", "count", info.stored());
            }
        }))).exceptionally(e -> null);
    }

    public void adminRemove(CommandSender sender, long id) {
        Messages m = this.plugin.messages();
        Listing lot = this.listings.get(id);
        if (lot == null) {
            m.send(sender, "admin-not-found", new Object[0]);
            return;
        }
        this.moveToStorage(lot).thenAccept(ok -> this.plugin.sync(() -> m.send(sender, ok != false ? "admin-done" : "admin-not-found", "count", ok != false ? 1 : 0)));
    }

    public void adminClear(CommandSender sender, String name) {
        Messages m = this.plugin.messages();
        ArrayList<CompletableFuture<Boolean>> futures = new ArrayList<CompletableFuture<Boolean>>();
        for (Listing lot : new ArrayList<Listing>(this.listings.values())) {
            if (!lot.sellerName().equalsIgnoreCase(name)) continue;
            futures.add(this.moveToStorage(lot));
        }
        if (futures.isEmpty()) {
            m.send(sender, "admin-not-found", new Object[0]);
            return;
        }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).thenRun(() -> this.plugin.sync(() -> {
            long done = futures.stream().filter(CompletableFuture::join).count();
            m.send(sender, "admin-done", "count", done);
        }));
    }

    private record RawListing(long id, String seller, String sellerName, byte[] item, String currency, double price, long created, long expires) {
    }

    public record JoinInfo(List<SaleLine> sales, int stored) {
    }

    public record SaleLine(String item, CurrencyType currency, double income) {
    }

    private record RawStored(long id, UUID owner, byte[] item, long created) {
    }
}

