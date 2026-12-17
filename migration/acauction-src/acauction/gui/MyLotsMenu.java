/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.entity.Player
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemStack
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.currency.CurrencyManager;
import dev.acauction.currency.CurrencyType;
import dev.acauction.gui.AuctionHolder;
import dev.acauction.gui.Gui;
import dev.acauction.gui.MainMenu;
import dev.acauction.gui.StorageMenu;
import dev.acauction.gui.ViewState;
import dev.acauction.model.Listing;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class MyLotsMenu
extends AuctionHolder {
    private final Map<Integer, Long> lots = new HashMap<Integer, Long>();
    private final int sBack = this.slot("my", "back", 45);
    private final int sInfo = this.slot("my", "info", 49);
    private final int sStorage = this.slot("my", "storage", 53);

    public MyLotsMenu(AuctionPlugin plugin, Player player) {
        super(plugin, player);
        this.inventory = Bukkit.createInventory((InventoryHolder)this, (int)54, (Component)this.title("my", new Object[0]));
        List<Listing> mine = plugin.service().byOwner(player.getUniqueId());
        for (int i = 0; i < 45 && i < mine.size(); ++i) {
            this.inventory.setItem(i, Gui.lotItem(plugin, player, mine.get(i)));
            this.lots.put(i, mine.get(i).id());
        }
        this.inventory.setItem(this.sBack, Gui.button(plugin, "back", Material.ARROW, new Object[0]));
        Gui.storageButton(plugin, player, this.inventory, this.sStorage);
        this.inventory.setItem(this.sInfo, this.info("\u2026"));
        plugin.service().earnings(player.getUniqueId()).thenAccept(earned -> plugin.sync(() -> {
            CurrencyManager cm = plugin.currencies();
            this.inventory.setItem(this.sInfo, this.info(cm.format(CurrencyType.MONEY, earned.getOrDefault((Object)CurrencyType.MONEY, 0.0))));
        }));
    }

    private ItemStack info(String money) {
        return Gui.button(this.plugin, "info", Material.BOOK, "count", this.plugin.service().countOf(this.player.getUniqueId()), "limit", this.plugin.service().limitText(this.player), "money", money);
    }

    @Override
    public void click(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        Long id = this.lots.get(slot);
        if (id != null) {
            this.plugin.messages().sound(this.player, "click");
            this.plugin.service().cancel(this.player, id, () -> {
                if (this.isOpen()) {
                    new MyLotsMenu(this.plugin, this.player).open();
                }
            });
        } else if (slot == this.sBack) {
            this.plugin.messages().sound(this.player, "click");
            new MainMenu(this.plugin, this.player, new ViewState()).open();
        } else if (slot == this.sStorage) {
            this.plugin.messages().sound(this.player, "click");
            StorageMenu.open(this.plugin, this.player);
        }
    }
}

