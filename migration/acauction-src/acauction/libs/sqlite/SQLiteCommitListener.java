/*
 * Decompiled with CFR 0.152.
 */
package dev.acauction.libs.sqlite;

public interface SQLiteCommitListener {
    public void onCommit();

    public void onRollback();
}

