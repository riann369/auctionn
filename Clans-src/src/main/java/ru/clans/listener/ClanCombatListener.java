package ru.clans.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;
import ru.clans.economy.AcAuctionEconomy;
import ru.clans.storage.ClanStorage;
import ru.clans.telegram.TelegramBot;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class ClanCombatListener implements Listener {
    private final JavaPlugin plugin; private final ClanStorage storage;
    private final AcAuctionEconomy economy; private final TelegramBot telegram;
    private final java.util.Map<String,Long> alertCooldowns=new java.util.concurrent.ConcurrentHashMap<>();
    private boolean allowAlert(String key,long cooldown){long now=System.currentTimeMillis();Long old=alertCooldowns.get(key);if(old!=null&&now-old<cooldown)return false;alertCooldowns.put(key,now);return true;}
    public ClanCombatListener(JavaPlugin plugin,ClanStorage storage,AcAuctionEconomy economy,TelegramBot telegram){
        this.plugin=plugin;this.storage=storage;this.economy=economy;this.telegram=telegram;
    }
    private boolean canBuild(Player p,org.bukkit.Location at)throws Exception{
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return true;
        var territory=storage.territoryAt(at);if(territory.isEmpty())return true;
        var clan=storage.clanByPlayer(p.getUniqueId());return clan.isPresent()&&clan.get().id()==territory.get().clanId();
    }
    @EventHandler public void onBreak(BlockBreakEvent e){
        try{
            var t=storage.territoryAt(e.getBlock().getLocation());
            if(t.isPresent()&&!canBuild(e.getPlayer(),e.getBlock().getLocation())){
                e.setCancelled(true);e.getPlayer().sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<red>Это территория чужого клана."));
                if(telegram!=null&&plugin.getConfig().getBoolean("telegram.alert-on-block-break",true)
                    &&allowAlert("break:"+t.get().clanId()+":"+e.getPlayer().getUniqueId(),30000L))
                    telegram.sendToClan(t.get().clanId(),"⚠️ "+e.getPlayer().getName()+" ломает блоки на вашей территории.");
            }
        }catch(Exception ex){e.setCancelled(true);plugin.getLogger().warning("Territory check: "+ex.getMessage());}
    }
    @EventHandler public void onInteract(PlayerInteractEvent e){
        if(e.getClickedBlock()==null||e.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK)return;
        try{if(!canBuild(e.getPlayer(),e.getClickedBlock().getLocation())){e.setCancelled(true);e.getPlayer().sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<red>На чужой территории нельзя взаимодействовать с блоками."));}}
        catch(Exception ex){e.setCancelled(true);plugin.getLogger().warning("Territory interact: "+ex.getMessage());}
    }
    @EventHandler public void onBucketEmpty(PlayerBucketEmptyEvent e){
        try{var target=e.getBlock().getRelative(e.getBlockFace()).getLocation();if(!canBuild(e.getPlayer(),target))e.setCancelled(true);}
        catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onBucketFill(PlayerBucketFillEvent e){
        try{if(!canBuild(e.getPlayer(),e.getBlock().getLocation()))e.setCancelled(true);}
        catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onPlace(BlockPlaceEvent e){
        try{if(!canBuild(e.getPlayer(),e.getBlock().getLocation())){e.setCancelled(true);e.getPlayer().sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<red>Это территория чужого клана."));}}
        catch(Exception ex){e.setCancelled(true);plugin.getLogger().warning("Territory check: "+ex.getMessage());}
    }
    @EventHandler public void onExplosion(EntityExplodeEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{
            Set<Long> hit=new HashSet<>();
            e.blockList().removeIf(b->{try{var t=storage.territoryAt(b.getLocation());if(t.isPresent()){hit.add(t.get().clanId());return true;}return false;}catch(Exception ex){return true;}});
            if(telegram!=null&&plugin.getConfig().getBoolean("telegram.alert-on-explosion",true))
                for(long id:hit)if(allowAlert("explosion:"+id,15000L))telegram.sendToClan(id,"🚨 Взрыв остановлен на территории вашего клана. Проверьте базу!");
        }catch(Exception ignored){}
    }
    @EventHandler public void onBlockExplosion(BlockExplodeEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{
            Set<Long> hit=new HashSet<>();
            e.blockList().removeIf(b->{try{var t=storage.territoryAt(b.getLocation());if(t.isPresent()){hit.add(t.get().clanId());return true;}return false;}catch(Exception ex){return true;}});
            if(telegram!=null&&plugin.getConfig().getBoolean("telegram.alert-on-explosion",true))
                for(long id:hit)if(allowAlert("explosion:"+id,15000L))telegram.sendToClan(id,"🚨 Взрыв остановлен на территории вашего клана. Проверьте базу!");
        }catch(Exception ignored){}
    }
    @EventHandler public void onFluidFlow(BlockFromToEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{
            var to=storage.territoryAt(e.getToBlock().getLocation());if(to.isEmpty())return;
            var from=storage.territoryAt(e.getBlock().getLocation());
            if(from.isEmpty()||from.get().clanId()!=to.get().clanId())e.setCancelled(true);
        }catch(Exception ex){e.setCancelled(true);plugin.getLogger().warning("Territory fluid check: "+ex.getMessage());}
    }
    private boolean pistonCrossesTerritory(org.bukkit.block.Block piston,java.util.List<org.bukkit.block.Block> blocks,org.bukkit.block.BlockFace direction)throws Exception{
        var base=storage.territoryAt(piston.getLocation());
        for(var block:blocks){
            var from=storage.territoryAt(block.getLocation());
            var to=storage.territoryAt(block.getRelative(direction).getLocation());
            if(from.isEmpty()&&to.isEmpty())continue;
            if(base.isEmpty()||from.isEmpty()||to.isEmpty()||base.get().clanId()!=from.get().clanId()||base.get().clanId()!=to.get().clanId())return true;
        }
        return false;
    }
    @EventHandler public void onPistonExtend(BlockPistonExtendEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{
            if(pistonCrossesTerritory(e.getBlock(),e.getBlocks(),e.getDirection()))e.setCancelled(true);
        }catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onPistonRetract(BlockPistonRetractEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{
            if(pistonCrossesTerritory(e.getBlock(),e.getBlocks(),e.getDirection()))e.setCancelled(true);
        }catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onBurn(BlockBurnEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{if(storage.territoryAt(e.getBlock().getLocation()).isPresent())e.setCancelled(true);}
        catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onEntityChangeBlock(EntityChangeBlockEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{if(storage.territoryAt(e.getBlock().getLocation()).isPresent())e.setCancelled(true);}
        catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onHangingBreak(HangingBreakEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{
            var at=e.getEntity().getLocation();var t=storage.territoryAt(at);if(t.isEmpty())return;
            if(e instanceof HangingBreakByEntityEvent by&&by.getRemover() instanceof Player player&&canBuild(player,at))return;
            e.setCancelled(true);
        }catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onHangingPlace(HangingPlaceEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{if(!canBuild(e.getPlayer(),e.getEntity().getLocation()))e.setCancelled(true);}
        catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onArmorStandManipulate(PlayerArmorStandManipulateEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true))return;
        try{if(!canBuild(e.getPlayer(),e.getRightClicked().getLocation()))e.setCancelled(true);}
        catch(Exception ex){e.setCancelled(true);}
    }
    @EventHandler public void onMove(PlayerMoveEvent e){
        if(!plugin.getConfig().getBoolean("territory.enabled",true)||telegram==null||!plugin.getConfig().getBoolean("telegram.alert-on-entry",true)||e.getTo()==null)return;
        if(e.getFrom().getBlockX()==e.getTo().getBlockX()&&e.getFrom().getBlockY()==e.getTo().getBlockY()&&e.getFrom().getBlockZ()==e.getTo().getBlockZ())return;
        try{
            var to=storage.territoryAt(e.getTo());if(to.isEmpty())return;
            var from=storage.territoryAt(e.getFrom());if(from.isPresent()&&from.get().clanId()==to.get().clanId())return;
            var member=storage.clanByPlayer(e.getPlayer().getUniqueId());
            if(member.isPresent()&&member.get().id()==to.get().clanId())return;
            if(allowAlert("entry:"+to.get().clanId()+":"+e.getPlayer().getUniqueId(),30000L))
                telegram.sendToClan(to.get().clanId(),"⚠️ "+e.getPlayer().getName()+" зашёл на территорию вашего клана.");
        }catch(Exception ex){plugin.getLogger().warning("Territory entry: "+ex.getMessage());}
    }


    @EventHandler public void onFriendlyFire(EntityDamageByEntityEvent event){
        if(event.isCancelled()||!(event.getEntity() instanceof Player victim))return;
        Player attacker=null;
        if(event.getDamager() instanceof Player direct)attacker=direct;
        else if(event.getDamager() instanceof org.bukkit.entity.Projectile projectile&&projectile.getShooter() instanceof Player shooter)attacker=shooter;
        else if(event.getDamager() instanceof org.bukkit.entity.Tameable tameable&&tameable.getOwner() instanceof Player owner)attacker=owner;
        if(attacker==null||attacker.equals(victim))return;
        try{
            var ac=storage.clanByPlayer(attacker.getUniqueId());var vc=storage.clanByPlayer(victim.getUniqueId());
            if(ac.isEmpty()||vc.isEmpty())return;
            boolean same=ac.get().id()==vc.get().id();
            boolean allied=!same&&storage.isAllied(ac.get().id(),vc.get().id());
            if(allied){event.setCancelled(true);return;}
            if(same&&!storage.progress(ac.get().id()).pvpEnabled())event.setCancelled(true);
        }catch(Exception ex){plugin.getLogger().warning("Friendly-fire check: "+ex.getMessage());event.setCancelled(true);}
    }
    @EventHandler public void onHomeDamage(org.bukkit.event.entity.EntityDamageEvent event){
        if(!(event.getEntity() instanceof Player player))return;
        // Teleport cancellation is handled by the pending teleport task in the command executor.
    }

    @EventHandler public void onPlayerAttack(EntityDamageByEntityEvent event){
        if(!plugin.getConfig().getBoolean("territory.enabled",true)||telegram==null||!plugin.getConfig().getBoolean("telegram.alert-on-pvp",true))return;
        if(event.isCancelled()||!(event.getEntity() instanceof Player victim))return;
        Player attacker=null;
        if(event.getDamager() instanceof Player direct)attacker=direct;
        else if(event.getDamager() instanceof org.bukkit.entity.Projectile projectile&&projectile.getShooter() instanceof Player shooter)attacker=shooter;
        if(attacker==null)return;
        try{
            var clan=storage.clanByPlayer(victim.getUniqueId());if(clan.isEmpty())return;
            var territory=storage.territoryAt(victim.getLocation());
            if(territory.isEmpty()||territory.get().clanId()!=clan.get().id())return;
            var attackerClan=storage.clanByPlayer(attacker.getUniqueId());
            if(attackerClan.isPresent()&&attackerClan.get().id()==clan.get().id())return;
            String key="pvp:"+clan.get().id()+":"+attacker.getUniqueId()+":"+victim.getUniqueId();
            if(!allowAlert(key,30000L))return;
            telegram.sendToClan(clan.get().id(),"🚨 "+attacker.getName()+" атакует участника "+victim.getName()+" на территории клана!");
        }catch(Exception ex){plugin.getLogger().warning("Telegram PvP alert: "+ex.getMessage());}
    }

    @EventHandler public void onDeath(PlayerDeathEvent event){
        Player victim=event.getEntity(),killer=victim.getKiller();
        try{
            if(killer==null||killer.getUniqueId().equals(victim.getUniqueId())){storage.recordDeathStat(victim.getUniqueId());return;}
            var kc=storage.clanByPlayer(killer.getUniqueId());var vc=storage.clanByPlayer(victim.getUniqueId());
            if(kc.isPresent()&&vc.isPresent()&&(kc.get().id()==vc.get().id()||storage.isAllied(kc.get().id(),vc.get().id()))){storage.recordDeathStat(victim.getUniqueId());return;}
            storage.recordPvpStats(killer.getUniqueId(),victim.getUniqueId());
            if(!storage.recordKill(killer.getUniqueId(),victim.getUniqueId(),plugin.getConfig().getLong("pvp.anti-farm-cooldown-seconds",600)*1000L))return;
            if(!plugin.getConfig().getBoolean("pvp.rewards-enabled", false))return;
            if(!economy.available())return;
            boolean war=kc.isPresent()&&vc.isPresent()&&storage.atWar(kc.get().id(),vc.get().id());
            if(war)storage.addClanXp(kc.get().id(),100);
            int min=plugin.getConfig().getInt(war?"pvp.war-reward-min":"pvp.reward-min",war?200:100);
            int max=plugin.getConfig().getInt(war?"pvp.war-reward-max":"pvp.reward-max",war?600:300);
            if(min<0||max<min||max==Integer.MAX_VALUE){plugin.getLogger().warning("Invalid PvP reward range in config.yml");return;}
            double reward=ThreadLocalRandom.current().nextInt(min,max+1);
            economy.deposit(killer,reward);
            if(kc.isPresent())storage.addClanXp(kc.get().id(),10);
            killer.sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<gradient:#00E5FF:#9B5CFF>CLANS</gradient> <gray>За победу начислено <green>"+(long)reward+" монет</green>."));
        }catch(Exception ex){plugin.getLogger().warning("PvP / territory: "+ex.getMessage());}
    }
}