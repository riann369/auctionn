/*
 * Decompiled with CFR 0.152.
 */
package dev.acauction.libs.sqlite;

import dev.acauction.libs.sqlite.SQLiteErrorCode;
import java.sql.SQLException;

public class SQLiteException
extends SQLException {
    private SQLiteErrorCode resultCode;

    public SQLiteException(String message, SQLiteErrorCode resultCode) {
        super(message, null, resultCode.code & 0xFF);
        this.resultCode = resultCode;
    }

    public SQLiteErrorCode getResultCode() {
        return this.resultCode;
    }
}

