package ru.clans.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import ru.clans.storage.ClanStorage;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClanChatListener implements Listener {
    private static final Set<UUID> ENABLED=ConcurrentHashMap.newKeySet();
    private final JavaPlugin plugin; private final ClanStorage storage;
    public ClanChatListener(JavaPlugin plugin,ClanStorage storage){this.plugin=plugin;this.storage=storage;}
    public static boolean toggle(UUID id){if(ENABLED.remove(id))return false;ENABLED.add(id);return true;}
    @EventHandler public void onChat(AsyncChatEvent event){
        Player sender=event.getPlayer();if(!ENABLED.contains(sender.getUniqueId()))return;
        event.setCancelled(true);
        String content=PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin,()->{
            try{
                var clan=storage.clanByPlayer(sender.getUniqueId());
                if(clan.isEmpty()){ENABLED.remove(sender.getUniqueId());sender.sendMessage(MiniMessage.miniMessage().deserialize("<red>Ты больше не состоишь в клане."));return;}
                String rank=storage.rank(sender.getUniqueId());
                String label=switch(rank==null?"MEMBER":rank){
                    case "FOUNDER"->"Основатель";case "DEPUTY"->"Заместитель";case "GUARDIAN"->"Гвардиан";
                    case "FIGHTER"->"Боец";case "HELPER"->"Помощник";default->"Участник";};
                String format=plugin.getConfig().getString("messages.chat-format","<gradient:#00E5FF:#9B5CFF>[{clan}]</gradient> <gray>[{rank}]</gray> <white>{player}: {message}");
                format=format.replace("{clan}",escape(clan.get().name())).replace("{rank}",escape(label))
                    .replace("{player}",escape(sender.getName())).replace("{message}",escape(content));
                var line=MiniMessage.miniMessage().deserialize(format);
                for(Player online:Bukkit.getOnlinePlayers()){
                    var member=storage.clanByPlayer(online.getUniqueId());
                    if(member.isPresent()&&member.get().id()==clan.get().id())online.sendMessage(line);
                }
            }catch(Exception ex){plugin.getLogger().warning("Clan chat: "+ex.getMessage());}
        });
    }
    private String escape(String text){return MiniMessage.miniMessage().escapeTags(text);}
}