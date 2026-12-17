/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  org.bukkit.Bukkit
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.entity.Player
 */
package dev.acauction.bounty;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyType;
import dev.acauction.storage.Database;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

public final class BountyManager {
    private final AuctionPlugin plugin;
    private final Map<UUID, Bounty> cache = new ConcurrentHashMap<UUID, Bounty>();

    public BountyManager(AuctionPlugin p) {
        this.plugin = p;
    }

    public void load() {
        List<Bounty> rows = this.plugin.database().<List<Bounty>>submit(c -> {
            ArrayList<Bounty> out = new ArrayList<Bounty>();
            try (Statement s = c.createStatement();
                 ResultSet r = s.executeQuery("SELECT target,target_name,amount FROM ac_bounties");){
                while (r.next()) {
                    try {
                        out.add(new Bounty(UUID.fromString(r.getString(1)), r.getString(2), r.getDouble(3)));
                    }
                    catch (Exception exception) {}
                }
            }
            return out;
        }).join();
        rows.forEach(b -> this.cache.put(b.target(), b));
    }

    public Collection<Bounty> all() {
        return this.cache.values();
    }

    public Bounty get(UUID id) {
        return this.cache.get(id);
    }

    public boolean add(Player contributor, OfflinePlayer target, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0 || amount > this.plugin.getConfig().getDouble("bounty.maximum", 1.0E9)) {
            return false;
        }
        if (target.getUniqueId().equals(contributor.getUniqueId()) && !this.plugin.getConfig().getBoolean("bounty.allow-self", false)) {
            return false;
        }
        if (amount < this.plugin.getConfig().getDouble("bounty.minimum", 10.0)) {
            return false;
        }
        if (!this.plugin.currencies().withdraw(CurrencyType.MONEY, (OfflinePlayer)contributor, amount)) {
            return false;
        }
        UUID id = target.getUniqueId();
        String name = target.getName() == null ? id.toString() : target.getName();
        Bounty old = this.cache.get(id);
        double total = (old == null ? 0.0 : old.amount()) + amount;
        Bounty next = new Bounty(id, name, total);
        this.cache.put(id, next);
        this.plugin.database().submit(c -> {
            c.setAutoCommit(false);
            try {
                Database.update(c, "INSERT INTO ac_bounties(target,target_name,amount) VALUES(?,?,?) ON CONFLICT(target) DO UPDATE SET target_name=excluded.target_name,amount=excluded.amount", id.toString(), name, total);
                Database.insert(c, "INSERT INTO ac_bounty_contributions(target,contributor,amount,created) VALUES(?,?,?,?)", id.toString(), contributor.getUniqueId().toString(), amount, System.currentTimeMillis());
                c.commit();
                Object var8_6 = null;
                return var8_6;
            }
            catch (Exception e) {
                c.rollback();
                throw e;
            }
            finally {
                c.setAutoCommit(true);
            }
        }).exceptionally(e -> {
            if (old == null) {
                this.cache.remove(id);
            } else {
                this.cache.put(id, old);
            }
            this.plugin.currencies().deposit(CurrencyType.MONEY, (OfflinePlayer)contributor, amount);
            return null;
        });
        return true;
    }

    public void payout(Player killer, Player victim) {
        Bounty b = this.cache.remove(victim.getUniqueId());
        if (b == null || killer.getUniqueId().equals(victim.getUniqueId())) {
            if (b != null) {
                this.cache.put(b.target(), b);
            }
            return;
        }
        this.plugin.database().submit(c -> {
            Database.update(c, "DELETE FROM ac_bounties WHERE target=?", b.target().toString());
            return null;
        });
        this.plugin.currencies().deposit(CurrencyType.MONEY, (OfflinePlayer)killer, b.amount());
        Bukkit.broadcast((Component)MiniMessage.miniMessage().deserialize("<gradient:#ffb347:#ff416c><bold>BOUNTY</bold></gradient> <white>" + killer.getName() + " \u043f\u043e\u043b\u0443\u0447\u0438\u043b " + String.format(Locale.US, "%.2f", b.amount()) + " MONEY \u0437\u0430 \u0443\u0431\u0438\u0439\u0441\u0442\u0432\u043e " + victim.getName() + "!"));
    }

    public record Bounty(UUID target, String name, double amount) {
    }
}

