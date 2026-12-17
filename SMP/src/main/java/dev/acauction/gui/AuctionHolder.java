/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.entity.Player
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.InventoryHolder
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.text.Messages;
import dev.acauction.text.TextFormatter;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public abstract class AuctionHolder
implements InventoryHolder {
    protected final AuctionPlugin plugin;
    protected final Player player;
    protected Inventory inventory;

    protected AuctionHolder(AuctionPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
    }

    public Inventory getInventory() {
        return this.inventory;
    }

    public abstract void click(InventoryClickEvent var1);

    public void open() {
        this.player.openInventory(this.inventory);
    }

    protected boolean isOpen() {
        return this.player.isOnline() && this.player.getOpenInventory().getTopInventory().getHolder() == this;
    }

    protected int slot(String menu, String name, int fallback) {
        int value = this.plugin.getConfig().getInt("gui.slots." + menu + "." + name, fallback);
        return Math.max(45, Math.min(53, value));
    }

    protected Component title(String key, Object ... pairs) {
        return TextFormatter.parse(Messages.fill(this.plugin.getConfig().getString("gui.titles." + key, key), pairs));
    }
}

