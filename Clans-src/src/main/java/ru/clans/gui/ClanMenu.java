package ru.clans.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import ru.clans.storage.ClanStorage;
import java.util.List;

public final class ClanMenu implements Listener {
    private static final MiniMessage MM=MiniMessage.miniMessage();
    private final JavaPlugin plugin; private final ClanStorage storage;
    public ClanMenu(JavaPlugin plugin,ClanStorage storage){this.plugin=plugin;this.storage=storage;}

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory(){return inventory;}
    }
    private ItemStack item(Material material,String name,String... lore){
        ItemStack stack=new ItemStack(material);ItemMeta meta=stack.getItemMeta();
        meta.displayName(MM.deserialize(name));
        if(lore.length>0)meta.lore(java.util.Arrays.stream(lore).map(MM::deserialize).toList());
        stack.setItemMeta(meta);return stack;
    }
    public void open(Player player){
        Holder holder=new Holder();
        Inventory inv=Bukkit.createInventory(holder,27,MM.deserialize("<gradient:#00E5FF:#9B5CFF><bold>Меню клана</bold></gradient>"));
        holder.inventory=inv;
        try{
            var clan=storage.clanByPlayer(player.getUniqueId());
            if(clan.isPresent()){
                inv.setItem(10,item(Material.BOOK,"<aqua>Информация","<gray>Название, описание, основатель"));
                inv.setItem(11,item(Material.PLAYER_HEAD,"<aqua>Участники","<gray>Состав и ранги"));
                inv.setItem(12,item(Material.GOLD_INGOT,"<gold>Банк","<gray>Баланс и операции"));
                inv.setItem(13,item(Material.IRON_SWORD,"<red>Войны","<gray>Состояние войны и команды"));
                inv.setItem(14,item(Material.MAP,"<green>Территория","<gray>Защита и выделение"));
                inv.setItem(15,item(Material.BOOKSHELF,"<light_purple>Статистика","<gray>Убийства и смерти"));
                inv.setItem(16,item(Material.PAPER,"<yellow>Клановый чат","<gray>Включить или выключить"));
                inv.setItem(17,item(Material.WRITABLE_BOOK,"<aqua>Заявки в клан","<gray>Просмотр заявок на вступление"));
                inv.setItem(18,item(Material.SHIELD,"<gold>Союзники","<gray>Союзы и предложения других кланов"));
            }else{
                inv.setItem(13,item(Material.EMERALD,"<green>Создать клан","<gray>Стоимость: 10 000 монет","<white>Введи в чат: /clan create [имя]"));
                inv.setItem(15,item(Material.WRITABLE_BOOK,"<aqua>Список кланов","<gray>Посмотреть существующие кланы"));
            }
            inv.setItem(22,item(Material.KNOWLEDGE_BOOK,"<gradient:#00E5FF:#9B5CFF>Помощь","<gray>Все доступные команды"));
            inv.setItem(26,item(Material.BARRIER,"<red>Закрыть"));
        }catch(Exception e){plugin.getLogger().warning("Clan menu: "+e.getMessage());}
        player.openInventory(inv);
    }
    @EventHandler public void onDrag(InventoryDragEvent event){
        if(event.getView().getTopInventory().getHolder() instanceof Holder)event.setCancelled(true);
    }
    @EventHandler public void onClick(InventoryClickEvent event){
        if(!(event.getView().getTopInventory().getHolder() instanceof Holder))return;
        event.setCancelled(true);
        if(!(event.getWhoClicked() instanceof Player player)||event.getClickedInventory()!=event.getView().getTopInventory())return;
        String command=null;
        try{
            boolean member=storage.clanByPlayer(player.getUniqueId()).isPresent();
            command=switch(event.getSlot()){
                case 10->member?"clan info":null;
                case 11->member?"clan members":null;
                case 12->member?"clan bank":null;
                case 13->member?"clan wars":null;
                case 14->member?"clan territory":null;
                case 15->member?"clan stats":"clan list";
                case 16->member?"clan chat":null;
                case 17->member?"clan applications":null;
                case 18->member?"clan allies":null;
                case 22->"clan help";case 26->"";default->null;
            };
            player.closeInventory();
            if(command!=null&&!command.isBlank())player.performCommand(command);
            else if(event.getSlot()==13&&!member)player.sendMessage(MM.deserialize("<gray>Чтобы создать клан, напиши <aqua>/clan create [имя]</aqua>."));
            else if(event.getSlot()!=26)player.sendMessage(MM.deserialize("<gray>Сначала вступи в клан или создай свой."));
        }catch(Exception ex){plugin.getLogger().warning("Clan menu click: "+ex.getMessage());player.closeInventory();}
    }
}