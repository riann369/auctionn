/*
 * Decompiled with CFR 0.152.
 */
package dev.acauction.libs.sqlite.javax;

import dev.acauction.libs.sqlite.SQLiteConfig;
import dev.acauction.libs.sqlite.SQLiteDataSource;
import dev.acauction.libs.sqlite.javax.SQLitePooledConnection;
import java.sql.SQLException;
import javax.sql.ConnectionPoolDataSource;
import javax.sql.PooledConnection;

public class SQLiteConnectionPoolDataSource
extends SQLiteDataSource
implements ConnectionPoolDataSource {
    public SQLiteConnectionPoolDataSource() {
    }

    public SQLiteConnectionPoolDataSource(SQLiteConfig config) {
        super(config);
    }

    @Override
    public PooledConnection getPooledConnection() throws SQLException {
        return this.getPooledConnection(null, null);
    }

    @Override
    public PooledConnection getPooledConnection(String user, String password) throws SQLException {
        return new SQLitePooledConnection(this.getConnection(user, password));
    }
}

