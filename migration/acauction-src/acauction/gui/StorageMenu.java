/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.command.CommandSender
 *  org.bukkit.entity.Player
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemStack
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.auction.AuctionService;
import dev.acauction.auction.Items;
import dev.acauction.gui.AuctionHolder;
import dev.acauction.gui.Gui;
import dev.acauction.gui.MainMenu;
import dev.acauction.gui.ViewState;
import dev.acauction.model.StoredItem;
import dev.acauction.text.Messages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class StorageMenu
extends AuctionHolder {
    private final List<StoredItem> items;
    private final Map<Integer, StoredItem> bySlot = new HashMap<Integer, StoredItem>();
    private final int sBack;
    private final int sClaimAll;

    public static void open(AuctionPlugin plugin, Player player) {
        ((CompletableFuture)plugin.service().loadStorage(player.getUniqueId(), 45).thenAccept(items -> plugin.sync(() -> {
            if (player.isOnline()) {
                new StorageMenu(plugin, player, (List<StoredItem>)items).open();
            }
        }))).exceptionally(e -> {
            plugin.sync(() -> plugin.messages().send((CommandSender)player, "error", new Object[0]));
            return null;
        });
    }

    private StorageMenu(AuctionPlugin plugin, Player player, List<StoredItem> items) {
        super(plugin, player);
        this.items = new ArrayList<StoredItem>(items);
        this.sBack = this.slot("storage", "back", 45);
        this.sClaimAll = this.slot("storage", "claim-all", 49);
        this.inventory = Bukkit.createInventory((InventoryHolder)this, (int)54, (Component)this.title("storage", new Object[0]));
        for (int i = 0; i < 45 && i < this.items.size(); ++i) {
            this.inventory.setItem(i, Gui.storedItem(plugin, this.items.get(i)));
            this.bySlot.put(i, this.items.get(i));
        }
        this.inventory.setItem(this.sBack, Gui.button(plugin, "back", Material.ARROW, new Object[0]));
        this.inventory.setItem(this.sClaimAll, Gui.button(plugin, "claim-all", Material.HOPPER, new Object[0]));
    }

    @Override
    public void click(InventoryClickEvent event) {
        Messages m = this.plugin.messages();
        int slot = event.getRawSlot();
        UUID uuid = this.player.getUniqueId();
        AuctionService service = this.plugin.service();
        StoredItem stored = this.bySlot.get(slot);
        if (stored != null) {
            if (!Items.canFit(this.player, List.of(stored.item()))) {
                m.sound(this.player, "error");
                m.actionBar(this.player, "inventory-full", new Object[0]);
                return;
            }
            service.claim(uuid, stored.id()).thenAccept(ok -> this.plugin.sync(() -> {
                if (ok.booleanValue()) {
                    service.deliver(uuid, stored.item());
                    m.send((CommandSender)this.player, "claimed", new Object[0]);
                    m.sound(this.player, "success");
                }
                if (this.isOpen()) {
                    StorageMenu.open(this.plugin, this.player);
                }
            }));
        } else if (slot == this.sBack) {
            m.sound(this.player, "click");
            new MainMenu(this.plugin, this.player, new ViewState()).open();
        } else if (slot == this.sClaimAll) {
            this.claimAll();
        }
    }

    private void claimAll() {
        Messages m = this.plugin.messages();
        UUID uuid = this.player.getUniqueId();
        AuctionService service = this.plugin.service();
        ArrayList<StoredItem> list = new ArrayList<StoredItem>(this.items);
        List<ItemStack> stacks = list.stream().map(StoredItem::item).toList();
        List<Integer> fit = Items.fitting(this.player, stacks);
        if (fit.isEmpty()) {
            m.sound(this.player, "error");
            m.actionBar(this.player, "inventory-full", new Object[0]);
            return;
        }
        List<Long> ids = fit.stream().map(i -> ((StoredItem)list.get((int)i)).id()).toList();
        service.claimMany(uuid, ids).thenAccept(done -> this.plugin.sync(() -> {
            for (StoredItem stored : list) {
                if (!done.contains(stored.id())) continue;
                service.deliver(uuid, stored.item());
            }
            if (!done.isEmpty()) {
                m.send((CommandSender)this.player, "claimed", new Object[0]);
                m.sound(this.player, "success");
            }
            if (this.isOpen()) {
                StorageMenu.open(this.plugin, this.player);
            }
        }));
    }
}

