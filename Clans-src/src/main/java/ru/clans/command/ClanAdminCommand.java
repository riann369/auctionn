package ru.clans.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;
import ru.clans.storage.ClanStorage;
import java.util.List;
import java.util.Locale;

public final class ClanAdminCommand implements CommandExecutor, TabCompleter {
    private final JavaPlugin plugin; private final ClanStorage storage;
    public ClanAdminCommand(JavaPlugin plugin,ClanStorage storage){this.plugin=plugin;this.storage=storage;}
    private void send(CommandSender s,String text){s.sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<gradient:#00E5FF:#9B5CFF><bold>CLANS ADMIN</bold></gradient> <dark_gray>»</dark_gray> "+text));}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] a){
        if(!sender.hasPermission("clans.admin")){send(sender,"<red>Нет прав.");return true;}
        if(a.length==0){send(sender,"<gray>/clanadmin reload|info|delete|setrank|addmoney|removemoney|endwar");return true;}
        try{
            switch(a[0].toLowerCase(Locale.ROOT)){
                case "reload"->{plugin.reloadConfig();send(sender,"<green>Конфиг перезагружен.");}
                case "info"->{
                    if(a.length<2){send(sender,"<red>/clanadmin info [клан]");break;}
                    var c=storage.clanByName(a[1]).orElse(null);if(c==null){send(sender,"<red>Клан не найден.");break;}
                    send(sender,"<white>"+c.name()+" <gray>id="+c.id()+"; owner="+c.owner()+"; members="+storage.members(c.id()).size()+"; bank="+c.bank());
                }
                case "delete"->{
                    if(a.length<2){send(sender,"<red>/clanadmin delete [клан]");break;}
                    var c=storage.clanByName(a[1]).orElse(null);if(c==null){send(sender,"<red>Клан не найден.");break;}
                    storage.disband(c.id());send(sender,"<green>Клан "+c.name()+" удалён.");
                }
                case "setrank"->{
                    if(a.length<3){send(sender,"<red>/clanadmin setrank [игрок] [rank]");break;}
                    String rank=switch(a[2].toLowerCase(Locale.ROOT)){
                        case "founder"->"FOUNDER";case "deputy"->"DEPUTY";case "guardian"->"GUARDIAN";
                        case "fighter"->"FIGHTER";case "helper"->"HELPER";case "member"->"MEMBER";default->null;};
                    if(rank==null){send(sender,"<red>Неизвестный ранг.");break;}
                    OfflinePlayer target=Bukkit.getOfflinePlayer(a[1]);
                    if(storage.clanByPlayer(target.getUniqueId()).isEmpty()){send(sender,"<red>Игрок не состоит в клане.");break;}
                    var clan=storage.clanByPlayer(target.getUniqueId()).orElseThrow();
                    if(rank.equals("FOUNDER")&&!clan.owner().equals(target.getUniqueId())){send(sender,"<red>Передать лидерство можно только через команду /clan leader.");break;}
                    if(!rank.equals("FOUNDER")&&clan.owner().equals(target.getUniqueId())){send(sender,"<red>Нельзя снять ранг с основателя без передачи лидерства.");break;}
                    storage.setRank(target.getUniqueId(),rank);send(sender,"<green>Ранг игрока обновлён.");
                }
                case "addmoney","removemoney"->{
                    if(a.length<3){send(sender,"<red>/clanadmin "+a[0]+" [клан] [сумма]");break;}
                    var c=storage.clanByName(a[1]).orElse(null);if(c==null){send(sender,"<red>Клан не найден.");break;}
                    double amount;try{amount=Double.parseDouble(a[2]);}catch(NumberFormatException ex){send(sender,"<red>Неверная сумма.");break;}
                    if(!Double.isFinite(amount)||amount<=0){send(sender,"<red>Сумма должна быть больше нуля.");break;}
                    if(a[0].equalsIgnoreCase("removemoney"))amount=-amount;
                    if(!storage.changeBank(c.id(),amount)){send(sender,"<red>Недостаточно средств в банке.");break;}
                    send(sender,"<green>Баланс банка обновлён: "+(amount>0?"+":"")+(long)amount+".");
                }
                case "endwar"->{
                    if(a.length<2){send(sender,"<red>/clanadmin endwar [клан]");break;}
                    var c=storage.clanByName(a[1]).orElse(null);if(c==null){send(sender,"<red>Клан не найден.");break;}
                    storage.endWars(c.id());send(sender,"<green>Войны клана завершены.");
                }
                default->send(sender,"<gray>/clanadmin reload|info|delete|setrank|addmoney|removemoney|endwar");
            }
        }catch(Exception e){plugin.getLogger().warning("Clan admin command: "+e.getMessage());send(sender,"<red>Ошибка. Подробности в консоли.");}
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if(args.length==1)return List.of("reload","info","delete","setrank","addmoney","removemoney","endwar").stream().filter(x->x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if(args.length==2&&(args[0].equalsIgnoreCase("info")||args[0].equalsIgnoreCase("delete")||args[0].equalsIgnoreCase("addmoney")||args[0].equalsIgnoreCase("removemoney")||args[0].equalsIgnoreCase("endwar")))try{return storage.listClanNames().stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();}catch(Exception ignored){}
        if(args.length==3&&args[0].equalsIgnoreCase("setrank"))return List.of("founder","deputy","guardian","fighter","helper","member");
        return List.of();
    }
}