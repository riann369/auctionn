/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.configuration.file.FileConfiguration
 */
package dev.acauction.storage;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;
import org.bukkit.configuration.file.FileConfiguration;

public final class Database {
    private final String url;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AcAuction-SQL");
        t.setDaemon(true);
        return t;
    });
    private volatile Connection connection;

    public Database(FileConfiguration cfg, File folder, Logger log) {
        this.url = "jdbc:sqlite:" + new File(folder, "auction.db").getAbsolutePath();
    }

    private Connection connection() throws SQLException {
        if (this.connection == null || this.connection.isClosed()) {
            this.connection = DriverManager.getConnection(this.url);
            try (Statement s = this.connection.createStatement();){
                s.execute("PRAGMA journal_mode=WAL");
                s.execute("PRAGMA foreign_keys=ON");
            }
        }
        return this.connection;
    }

    public <T> CompletableFuture<T> submit(SqlTask<T> task) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return task.run(this.connection());
            }
            catch (Exception e) {
                throw new CompletionException(e);
            }
        }, this.executor);
    }

    public void createTables() {
        this.submit(c -> {
            try (Statement s = c.createStatement();){
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ac_balances(player TEXT NOT NULL,currency TEXT NOT NULL,amount REAL NOT NULL,PRIMARY KEY(player,currency))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ac_listings(id INTEGER PRIMARY KEY AUTOINCREMENT,seller TEXT,seller_name TEXT,item BLOB,currency TEXT,price REAL,created INTEGER,expires INTEGER)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ac_storage(id INTEGER PRIMARY KEY AUTOINCREMENT,owner TEXT,item BLOB,created INTEGER)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ac_sales(id INTEGER PRIMARY KEY AUTOINCREMENT,seller TEXT,buyer_name TEXT,item_name TEXT,currency TEXT,price REAL,income REAL,created INTEGER,notified INTEGER)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ac_bounties(target TEXT PRIMARY KEY,target_name TEXT,amount REAL NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ac_bounty_contributions(id INTEGER PRIMARY KEY AUTOINCREMENT,target TEXT,contributor TEXT,amount REAL,created INTEGER)");
            }
            return null;
        }).join();
    }

    public static PreparedStatement prepare(Connection c, String sql, Object ... args) throws SQLException {
        PreparedStatement p = c.prepareStatement(sql);
        for (int i = 0; i < args.length; ++i) {
            p.setObject(i + 1, args[i]);
        }
        return p;
    }

    public static int update(Connection c, String sql, Object ... args) throws SQLException {
        try (PreparedStatement p = Database.prepare(c, sql, args);){
            int n = p.executeUpdate();
            return n;
        }
    }

    public static long insert(Connection c, String sql, Object ... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql, 1);){
            long l;
            block13: {
                for (int i = 0; i < args.length; ++i) {
                    p.setObject(i + 1, args[i]);
                }
                p.executeUpdate();
                ResultSet r = p.getGeneratedKeys();
                try {
                    long l2 = l = r.next() ? r.getLong(1) : -1L;
                    if (r == null) break block13;
                }
                catch (Throwable throwable) {
                    if (r != null) {
                        try {
                            r.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                r.close();
            }
            return l;
        }
    }

    public void awaitIdle() {
        this.submit(c -> null).join();
    }

    public void close() {
        try {
            this.awaitIdle();
            if (this.connection != null) {
                this.connection.close();
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
        this.executor.shutdown();
    }

    @FunctionalInterface
    public static interface SqlTask<T> {
        public T run(Connection var1) throws Exception;
    }
}

