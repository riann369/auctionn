package ru.modeselector;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public final class ModeSelectorPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private NamespacedKey compassKey;
    private final Map<UUID, String> openMenus = new HashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        saveResource("menus.yml", false);
        compassKey = new NamespacedKey(this, "selector_compass");
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("ms")).setExecutor(this);
        getLogger().info("ModeSelector enabled.");
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private void giveCompass(Player player) {
        if (!getConfig().getBoolean("compass.enabled", true) || player.hasPermission("modeselector.bypass")) return;
        int slot = Math.max(0, Math.min(8, getConfig().getInt("compass.slot", 5)));
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(getConfig().getString("compass.name", "&bВыбор режима")));
        List<String> lore = getConfig().getStringList("compass.lore").stream().map(this::color).toList();
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(compassKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        player.getInventory().setItem(slot, item);
    }

    private boolean isCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(compassKey, PersistentDataType.BYTE);
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        if (getConfig().getBoolean("compass.restore", true)) Bukkit.getScheduler().runTask(this, () -> giveCompass(event.getPlayer()));
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent event) {
        if (getConfig().getBoolean("compass.restore", true)) Bukkit.getScheduler().runTask(this, () -> giveCompass(event.getPlayer()));
    }
    @EventHandler public void onDrop(PlayerDropItemEvent event) {
        if (isCompass(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }
    @EventHandler public void onInteract(PlayerInteractEvent event) {
        if ((event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && isCompass(event.getItem())) {
            event.setCancelled(true);
            openMenu(event.getPlayer(), getConfig().getString("menu.default", "modes"));
        }
    }

    private void openMenu(Player player, String id) {
        var menus = getConfigFromMenus();
        String path = "menus." + id;
        if (!menus.contains(path)) { player.sendMessage(color("&cМеню '" + id + "' не найдено.")); return; }
        int size = menus.getInt(path + ".size", 27);
        if (size < 9 || size > 54 || size % 9 != 0) size = 27;
        String title = color(menus.getString(path + ".title", "&8Выбор режима"));
        Inventory inventory = Bukkit.createInventory(null, size, title);
        var section = menus.getConfigurationSection(path + ".items");
        if (section != null) for (String key : section.getKeys(false)) {
            int slot;
            try { slot = Integer.parseInt(key); } catch (NumberFormatException ignored) { continue; }
            if (slot < 0 || slot >= size) continue;
            String itemPath = path + ".items." + key;
            String name = color(menus.getString(itemPath + ".name", ""));
            String texture = menus.getString(itemPath + ".texture", "");
            Material material = Material.matchMaterial(menus.getString(itemPath + ".material", "STONE"));
            ItemStack item = "PLAYER_HEAD".equalsIgnoreCase(menus.getString(itemPath + ".material", ""))
                    && texture != null && !texture.isBlank() ? HeadUtil.createCustomHead(texture, name)
                    : new ItemStack(material == null ? Material.STONE : material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (!name.isBlank()) meta.setDisplayName(name);
                List<String> lore = menus.getStringList(itemPath + ".lore").stream().map(this::color).toList();
                if (!lore.isEmpty()) meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inventory.setItem(slot, item);
        }
        openMenus.put(player.getUniqueId(), id);
        player.openInventory(inventory);
    }

    private org.bukkit.configuration.file.FileConfiguration getConfigFromMenus() {
        return org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.File(getDataFolder(), "menus.yml"));
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !openMenus.containsKey(player.getUniqueId())) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;
        String id = openMenus.get(player.getUniqueId());
        var menus = getConfigFromMenus();
        String action = menus.getString("menus." + id + ".items." + event.getSlot() + ".action", "");
        if (action == null || action.isBlank()) return;
        if (action.startsWith("server:")) {
            String server = action.substring("server:".length()).trim();
            player.sendMessage(color("&7Подключение к серверу &f" + server + "&7..."));
            player.closeInventory();
            player.performCommand("server " + server);
        } else if (action.startsWith("command:")) {
            player.closeInventory();
            player.performCommand(action.substring(8).trim().replace("{player}", player.getName()));
        } else if (action.startsWith("console:")) {
            player.closeInventory();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), action.substring(8).trim().replace("{player}", player.getName()));
        } else if (action.startsWith("message:")) {
            player.sendMessage(color(action.substring(8).replace("{player}", player.getName())));
        } else if (action.equalsIgnoreCase("close")) player.closeInventory();
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player p && openMenus.containsKey(p.getUniqueId())) event.setCancelled(true);
    }
    @EventHandler public void onClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player p) openMenus.remove(p.getUniqueId());
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sender.sendMessage(color("&bModeSelector &7- /ms reload, /ms open <menu>, /ms give [player]"));
            return true;
        }
        if (!sender.hasPermission("modeselector.admin")) { sender.sendMessage(color("&cНет прав.")); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> { reloadConfig(); sender.sendMessage(color("&aКонфигурация перезагружена.")); }
            case "open" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Only players can open menus."); return true; }
                openMenu(p, args.length > 1 ? args[1] : getConfig().getString("menu.default", "modes"));
            }
            case "give" -> {
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) sender.sendMessage(color("&cИгрок не найден."));
                else { giveCompass(target); sender.sendMessage(color("&aКомпас выдан игроку " + target.getName())); }
            }
            default -> sender.sendMessage(color("&cНеизвестная команда. Используйте /ms help."));
        }
        return true;
    }
}
