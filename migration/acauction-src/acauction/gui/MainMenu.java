/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.file.FileConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.inventory.InventoryHolder
 */
package dev.acauction.gui;

import dev.acauction.AuctionPlugin;
import dev.acauction.auction.AuctionService;
import dev.acauction.auction.Category;
import dev.acauction.auction.SortMode;
import dev.acauction.currency.CurrencyType;
import dev.acauction.gui.AuctionHolder;
import dev.acauction.gui.ConfirmMenu;
import dev.acauction.gui.Gui;
import dev.acauction.gui.MyLotsMenu;
import dev.acauction.gui.StorageMenu;
import dev.acauction.gui.ViewState;
import dev.acauction.model.Listing;
import dev.acauction.text.Messages;
import dev.acauction.text.TextFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;

public final class MainMenu
extends AuctionHolder {
    private static final List<CurrencyType> CURRENCIES = Arrays.asList(null, CurrencyType.MONEY);
    private final ViewState state;
    private final Map<Integer, Long> lots = new HashMap<Integer, Long>();
    private final int pages;
    private final int sMy;
    private final int sStorage;
    private final int sDivider;
    private final int sPrevious;
    private final int sRefresh;
    private final int sNext;
    private final int sCurrency;
    private final int sCategory;
    private final int sSort;

    public MainMenu(AuctionPlugin plugin, Player player, ViewState state) {
        super(plugin, player);
        String currencyKey;
        this.state = state;
        this.sMy = this.slot("main", "my", 45);
        this.sStorage = this.slot("main", "storage", 46);
        this.sDivider = this.slot("main", "divider", 47);
        this.sPrevious = this.slot("main", "previous", 48);
        this.sRefresh = this.slot("main", "refresh", 49);
        this.sNext = this.slot("main", "next", 50);
        this.sCurrency = this.slot("main", "currency", 51);
        this.sCategory = this.slot("main", "category", 52);
        this.sSort = this.slot("main", "sort", 53);
        List<Listing> found = this.filtered();
        this.pages = Math.max(1, (found.size() + 44) / 45);
        state.page = Math.max(0, Math.min(state.page, this.pages - 1));
        this.inventory = Bukkit.createInventory((InventoryHolder)this, (int)54, (Component)this.title("main", "page", state.page + 1, "pages", this.pages));
        int from = state.page * 45;
        for (int i = 0; i < 45 && from + i < found.size(); ++i) {
            Listing lot = found.get(from + i);
            this.inventory.setItem(i, Gui.lotItem(plugin, player, lot));
            this.lots.put(i, lot.id());
        }
        AuctionService service = plugin.service();
        this.inventory.setItem(this.sMy, Gui.head(plugin, player, "my", "count", service.countOf(player.getUniqueId()), "limit", service.limitText(player)));
        Gui.storageButton(plugin, player, this.inventory, this.sStorage);
        this.inventory.setItem(this.sDivider, Gui.filler(Material.GRAY_STAINED_GLASS_PANE));
        this.inventory.setItem(this.sPrevious, Gui.button(plugin, "previous", Material.ARROW, new Object[0]));
        this.inventory.setItem(this.sRefresh, Gui.button(plugin, "refresh", Material.NETHER_STAR, "count", found.size(), "search", state.search.isEmpty() ? "\u2014" : state.search));
        String string = currencyKey = state.currency == null ? "ALL" : state.currency.name();
        Material currencyIcon = state.currency == null ? Material.EMERALD : (state.currency == CurrencyType.MONEY ? Material.GOLD_INGOT : Material.AMETHYST_SHARD);
        this.inventory.setItem(this.sCurrency, Gui.button(plugin, "currency", currencyIcon, this.options("currency-filters", List.of("ALL", "MONEY"), currencyKey), new Object[0]));
        this.inventory.setItem(this.sNext, Gui.button(plugin, "next", Material.ARROW, new Object[0]));
        this.inventory.setItem(this.sCategory, Gui.button(plugin, "category", Material.HOPPER, this.options("categories", Arrays.stream(Category.values()).map(Enum::name).toList(), state.category.name()), new Object[0]));
        this.inventory.setItem(this.sSort, Gui.button(plugin, "sort", Material.COMPARATOR, this.options("sorts", Arrays.stream(SortMode.values()).map(Enum::name).toList(), state.sort.name()), new Object[0]));
    }

    private List<Component> options(String section, List<String> names, String selected) {
        FileConfiguration cfg = this.plugin.getConfig();
        ArrayList<Component> out = new ArrayList<Component>();
        for (String name : names) {
            String label = cfg.getString("gui." + section + "." + name, name);
            String template = name.equals(selected) ? cfg.getString("gui.selected", "\u25b6 {value}") : cfg.getString("gui.unselected", "  {value}");
            out.add(TextFormatter.parse(Messages.fill(template, "value", label)));
        }
        return out;
    }

    private List<Listing> filtered() {
        String query = this.state.search.toLowerCase(Locale.ROOT);
        return this.plugin.service().all().stream().filter(l -> !l.expired()).filter(l -> this.state.currency == null || l.currency() == this.state.currency).filter(l -> this.state.category == Category.ALL || l.category() == this.state.category).filter(l -> query.isEmpty() || l.searchText().contains(query)).filter(l -> this.state.seller == null || l.seller().equals(this.state.seller)).sorted(this.state.sort.comparator).toList();
    }

    private void reopen() {
        new MainMenu(this.plugin, this.player, this.state).open();
    }

    @Override
    public void click(InventoryClickEvent event) {
        Messages m = this.plugin.messages();
        int slot = event.getRawSlot();
        boolean backwards = event.getClick().isRightClick();
        Long id = this.lots.get(slot);
        if (id != null) {
            this.lotClick(id);
            return;
        }
        if (slot == this.sMy) {
            m.sound(this.player, "click");
            new MyLotsMenu(this.plugin, this.player).open();
        } else if (slot == this.sStorage) {
            m.sound(this.player, "click");
            StorageMenu.open(this.plugin, this.player);
        } else if (slot == this.sPrevious) {
            if (this.state.page > 0) {
                --this.state.page;
                m.sound(this.player, "click");
                this.reopen();
            }
        } else if (slot == this.sNext) {
            if (this.state.page < this.pages - 1) {
                ++this.state.page;
                m.sound(this.player, "click");
                this.reopen();
            }
        } else if (slot == this.sRefresh) {
            m.sound(this.player, "refresh");
            this.reopen();
        } else if (slot == this.sCurrency) {
            int index = CURRENCIES.indexOf((Object)this.state.currency);
            this.state.currency = CURRENCIES.get(Math.floorMod(index + (backwards ? -1 : 1), CURRENCIES.size()));
            this.state.page = 0;
            m.sound(this.player, "click");
            this.reopen();
        } else if (slot == this.sCategory) {
            Category[] values = Category.values();
            this.state.category = values[Math.floorMod(this.state.category.ordinal() + (backwards ? -1 : 1), values.length)];
            this.state.page = 0;
            m.sound(this.player, "click");
            this.reopen();
        } else if (slot == this.sSort) {
            SortMode[] values = SortMode.values();
            this.state.sort = values[Math.floorMod(this.state.sort.ordinal() + (backwards ? -1 : 1), values.length)];
            this.state.page = 0;
            m.sound(this.player, "click");
            this.reopen();
        }
    }

    private void lotClick(long id) {
        Messages m = this.plugin.messages();
        AuctionService service = this.plugin.service();
        Listing lot = service.get(id);
        if (lot == null || lot.expired()) {
            m.send((CommandSender)this.player, "gone", new Object[0]);
            m.sound(this.player, "error");
            this.reopen();
            return;
        }
        if (lot.seller().equals(this.player.getUniqueId())) {
            m.sound(this.player, "click");
            service.cancel(this.player, id, () -> {
                if (this.isOpen()) {
                    this.reopen();
                }
            });
            return;
        }
        if (!this.plugin.currencies().available(lot.currency())) {
            m.sound(this.player, "error");
            m.actionBar(this.player, "currency-unavailable", new Object[0]);
            return;
        }
        if (this.plugin.currencies().balance(lot.currency(), (OfflinePlayer)this.player) < lot.price()) {
            m.sound(this.player, "error");
            m.actionBar(this.player, "not-enough", new Object[0]);
            return;
        }
        m.sound(this.player, "click");
        new ConfirmMenu(this.plugin, this.player, id, this.state).open();
    }
}

