/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.entity.Player
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemStack
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.gui.AuctionHolder;
import dev.acauction.gui.Gui;
import dev.acauction.gui.MainMenu;
import dev.acauction.gui.ViewState;
import dev.acauction.model.Listing;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class ConfirmMenu
extends AuctionHolder {
    private final long lotId;
    private final ViewState state;
    private boolean used;

    public ConfirmMenu(AuctionPlugin plugin, Player player, long lotId, ViewState state) {
        super(plugin, player);
        this.lotId = lotId;
        this.state = state;
        this.inventory = Bukkit.createInventory((InventoryHolder)this, (int)27, (Component)this.title("confirm", new Object[0]));
        ItemStack frame = Gui.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 9; ++i) {
            this.inventory.setItem(i, frame);
            this.inventory.setItem(18 + i, frame);
        }
        Listing lot = plugin.service().get(lotId);
        if (lot != null) {
            CurrencyManager cm = plugin.currencies();
            double balance = cm.balance(lot.currency(), (OfflinePlayer)player);
            ItemStack confirm = Gui.button(plugin, "confirm", Material.LIME_STAINED_GLASS_PANE, "price", cm.format(lot.currency(), lot.price()), "currency", cm.name(lot.currency()), "after", cm.format(lot.currency(), Math.max(0.0, balance - lot.price())));
            for (int slot : new int[]{10, 11, 12}) {
                this.inventory.setItem(slot, confirm.clone());
            }
            this.inventory.setItem(13, Gui.lotItem(plugin, player, lot));
        }
        ItemStack cancel = Gui.button(plugin, "cancel", Material.RED_STAINED_GLASS_PANE, new Object[0]);
        for (int slot : new int[]{14, 15, 16}) {
            this.inventory.setItem(slot, cancel.clone());
        }
    }

    private void back() {
        new MainMenu(this.plugin, this.player, this.state).open();
    }

    @Override
    public void click(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot >= 14 && slot <= 16) {
            this.plugin.messages().sound(this.player, "click");
            this.back();
        } else if (slot >= 10 && slot <= 12 && !this.used) {
            this.used = true;
            boolean started = this.plugin.service().buy(this.player, this.lotId, () -> {
                if (this.isOpen()) {
                    this.back();
                }
            });
            if (!started) {
                this.plugin.messages().sound(this.player, "error");
                this.back();
            }
        }
    }
}

