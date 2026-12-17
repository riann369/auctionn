package ru.clans.listener;
import org.bukkit.event.EventHandler;import org.bukkit.event.Listener;import org.bukkit.plugin.java.JavaPlugin;import ru.clans.storage.ClanStorage;import ru.clans.command.ClanCommand;
public final class ClanStoreListener implements Listener{
 private final JavaPlugin plugin;private final ClanStorage storage;
 public ClanStoreListener(JavaPlugin plugin,ClanStorage storage){this.plugin=plugin;this.storage=storage;}
 @EventHandler public void onClose(org.bukkit.event.inventory.InventoryCloseEvent event){
  if(!(event.getInventory().getHolder() instanceof ClanCommand.ClanStoreHolder holder))return;
  try{var inv=event.getInventory();int unlocked=ClanStorage.unlockedStoreSlots(storage.progress(holder.clanId()).level());
   for(int i=0;i<unlocked;i++){var item=inv.getItem(i);storage.saveStoreItem(holder.clanId(),i,item==null?null:item.serializeAsBytes());}
  }catch(Exception ex){plugin.getLogger().severe("Store save failed: "+ex.getMessage());}
 }
 @EventHandler public void onClick(org.bukkit.event.inventory.InventoryClickEvent event){
  if(!(event.getView().getTopInventory().getHolder() instanceof ClanCommand.ClanStoreHolder holder))return;
  int slot=event.getRawSlot();if(slot<0)return;
  try{int unlocked=ClanStorage.unlockedStoreSlots(storage.progress(holder.clanId()).level());
   if(slot<54&&slot>=unlocked)event.setCancelled(true);
   if(slot>=54&&event.isShiftClick())event.setCancelled(true);
  }catch(Exception ex){event.setCancelled(true);}
 }
 @EventHandler public void onDrag(org.bukkit.event.inventory.InventoryDragEvent event){
  if(!(event.getView().getTopInventory().getHolder() instanceof ClanCommand.ClanStoreHolder holder))return;
  try{int unlocked=ClanStorage.unlockedStoreSlots(storage.progress(holder.clanId()).level());for(int raw:event.getRawSlots())if(raw<54&&raw>=unlocked){event.setCancelled(true);return;}}
  catch(Exception ex){event.setCancelled(true);}
 }
}