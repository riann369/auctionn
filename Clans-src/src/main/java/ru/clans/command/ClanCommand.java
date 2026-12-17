package ru.clans.command;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import ru.clans.economy.EconomySMPEconomy;
import ru.clans.storage.ClanStorage;
import ru.clans.telegram.TelegramBot;
import ru.clans.gui.ClanMenu;
import java.sql.SQLException;
import java.util.*;

public final class ClanCommand implements TabExecutor {
    private static final MiniMessage MM=MiniMessage.miniMessage();
    private static final Map<String,String> RANKS=Map.of(
            "FOUNDER","Основатель","DEPUTY","Заместитель","GUARDIAN","Гвардиан",
            "FIGHTER","Боец","HELPER","Помощник","MEMBER","Участник");
    private final JavaPlugin plugin; private final ClanStorage db; private final EconomySMPEconomy economy; private final TelegramBot telegram; private final ClanMenu menu;
    private final Map<UUID,org.bukkit.Location[]> selections=new HashMap<>();
    public ClanCommand(JavaPlugin plugin,ClanStorage db,EconomySMPEconomy economy,TelegramBot telegram,ClanMenu menu){this.plugin=plugin;this.db=db;this.economy=economy;this.telegram=telegram;this.menu=menu;}
    private void msg(CommandSender s,String text){s.sendMessage(MM.deserialize(plugin.getConfig().getString("messages.prefix","")+text));}
    private boolean player(CommandSender s){if(s instanceof Player)return true;msg(s,"<red>Команда доступна только игроку.");return false;}
    private boolean has(Player p,String... ranks)throws SQLException{String r=db.rank(p.getUniqueId());return r!=null&&Arrays.asList(ranks).contains(r);}
    private OfflinePlayer target(String name){return Bukkit.getOfflinePlayer(name);}
    private String rankName(String rank){return RANKS.getOrDefault(rank,rank);}
    private boolean allowedWorld(Player player){
        if(!plugin.getConfig().getBoolean("world-restriction.enabled",true))return true;
        List<String> worlds=plugin.getConfig().getStringList("world-restriction.allowed-worlds");
        if(worlds.isEmpty())worlds=List.of("SMP");
        return worlds.stream().anyMatch(w->w.equalsIgnoreCase(player.getWorld().getName()));
    }
    private void worldDenied(Player player){
        msg(player,"<red>Команды кланов доступны только в мире SMP. Используй <yellow>/smp back</yellow>, чтобы вернуться в SMP.");
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] a){
        if(sender instanceof Player player&&!allowedWorld(player)){worldDenied(player);return true;}
        if(a.length==0){if(sender instanceof Player p)menu.open(p);else help(sender);return true;}
        if(a[0].equalsIgnoreCase("help")){help(sender);return true;}
        if(a[0].equalsIgnoreCase("list")){try{List<String> names=db.listClanNames();msg(sender,names.isEmpty()?"<gray>Кланов пока нет.":"<gradient:#00E5FF:#9B5CFF><bold>Кланы</bold></gradient>");names.forEach(n->msg(sender,"<white>• "+n));}catch(Exception e){fail(sender,e);}return true;}
        if(a[0].equalsIgnoreCase("top")){if(a.length>1&&a[1].equalsIgnoreCase("kills"))listTopKills(sender);else if(a.length>1&&(a[1].equalsIgnoreCase("bank")||a[1].equalsIgnoreCase("money")))listTopBank(sender);else if(a.length>1&&a[1].equalsIgnoreCase("deaths"))listTopDeaths(sender);else if(a.length>1&&a[1].equalsIgnoreCase("wars"))listTopWars(sender);else listTop(sender);return true;}
        if(a[0].equalsIgnoreCase("info")&&a.length>1){try{showInfo(sender,db.clanByName(a[1]).orElse(null));}catch(Exception e){fail(sender,e);}return true;}
        if(!player(sender))return true;
        Player p=(Player)sender;
        try{
            switch(a[0].toLowerCase(Locale.ROOT)){
                case "create" -> {
                    if(a.length<2){msg(p,"<red>Укажи название: /clan create [название]");break;}
                    String n=a[1];int max=plugin.getConfig().getInt("clan.max-name-length",16);
                    if(!n.matches("[A-Za-zА-Яа-яЁё0-9_]+")||n.length()>max){msg(p,"<red>Название: буквы, цифры и _, максимум "+max+" символов.");break;}
                    if(db.clanByPlayer(p.getUniqueId()).isPresent()){msg(p,"<red>Ты уже состоишь в клане.");break;}
                    if(db.clanNameExists(n)){msg(p,"<red>Такое название уже занято.");break;}
                    if(!economy.available()){msg(p,"<red>EconomySMP недоступен. Создание клана пока невозможно.");break;}
                    double cost=plugin.getConfig().getDouble("clan.creation-cost",10000);
                    if(!economy.withdraw(p,cost)){msg(p,"<red>Не хватает монет. Нужно "+(long)cost+".");break;}
                    try{db.createClan(n,p.getUniqueId());msg(p,"<green>Клан <gradient:#00E5FF:#9B5CFF>"+n+"</gradient> создан!");}
                    catch(Exception ex){economy.deposit(p,cost);throw ex;}
                }
                case "info" -> showInfo(p,db.clanByPlayer(p.getUniqueId()).orElse(null));
                case "apply" -> {
                    if(a.length<2){msg(p,"<red>/clan apply [название клана]");break;}
                    if(db.clanByPlayer(p.getUniqueId()).isPresent()){msg(p,"<red>Ты уже состоишь в клане.");break;}
                    var targetClan=db.clanByName(a[1]).orElse(null);if(targetClan==null){msg(p,"<red>Клан не найден.");break;}
                    if(db.members(targetClan.id()).size()>=plugin.getConfig().getInt("clan.max-members",20)){msg(p,"<red>В этом клане уже нет мест.");break;}
                    db.applyToClan(targetClan.id(),p.getUniqueId());msg(p,"<green>Заявка отправлена клану "+targetClan.name()+".");
                    notifyClan(targetClan.id(),"<yellow>"+p.getName()+" подал заявку на вступление. Посмотреть: /clan applications");
                }
                case "applications" -> {
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN","HELPER")){msg(p,"<red>Просматривать заявки могут только старшие ранги.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();var apps=db.applications(own.id());
                    msg(p,"<gradient:#00E5FF:#9B5CFF><bold>Заявки в клан</bold></gradient>");
                    if(apps.isEmpty())msg(p,"<gray>Новых заявок нет.");
                    for(var application:apps){String name=Optional.ofNullable(Bukkit.getOfflinePlayer(application.player()).getName()).orElse(application.player().toString().substring(0,8));msg(p,"<white>"+name+" <gray>— /clan approve "+name+" или /clan reject "+name);}
                }
                case "approve" -> {
                    if(a.length<2){msg(p,"<red>/clan approve [игрок]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN","HELPER")){msg(p,"<red>Нет прав принимать заявки.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();OfflinePlayer applicant=target(a[1]);
                    if(!db.acceptApplication(own.id(),applicant.getUniqueId(),plugin.getConfig().getInt("clan.max-members",20))){msg(p,"<red>Заявка не найдена или в клане нет мест.");break;}
                    msg(p,"<green>Заявка принята.");notifyClan(own.id(),"<green>"+(applicant.getName()==null?a[1]:applicant.getName())+" вступил в клан.");
                    if(applicant.isOnline())applicant.getPlayer().sendMessage(MM.deserialize(plugin.getConfig().getString("messages.prefix","")+"<green>Твою заявку приняли. Добро пожаловать!"));
                }
                case "reject" -> {
                    if(a.length<2){msg(p,"<red>/clan reject [игрок]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN","HELPER")){msg(p,"<red>Нет прав отклонять заявки.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();OfflinePlayer applicant=target(a[1]);
                    if(db.rejectApplication(own.id(),applicant.getUniqueId())){msg(p,"<gray>Заявка отклонена.");if(applicant.isOnline())applicant.getPlayer().sendMessage(MM.deserialize(plugin.getConfig().getString("messages.prefix","")+"<red>Твою заявку в клан "+own.name()+" отклонили."));}else msg(p,"<red>Заявка не найдена.");
                }
                case "invite" -> {
                    if(a.length<2){msg(p,"<red>/clan invite [игрок]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN","HELPER")){msg(p,"<red>У тебя нет прав приглашать.");break;}
                    Player t=Bukkit.getPlayerExact(a[1]);if(t==null){msg(p,"<red>Игрок должен быть онлайн.");break;}
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();if(db.clanByPlayer(t.getUniqueId()).isPresent()){msg(p,"<red>Игрок уже в клане.");break;}
                    db.invite(c.id(),t.getUniqueId(),p.getUniqueId());msg(p,"<green>Приглашение отправлено игроку "+t.getName()+".");msg(t,"<white>Тебя пригласили в клан <gradient:#00E5FF:#9B5CFF>"+c.name()+"</gradient>. Напиши <aqua>/clan accept</aqua>.");
                }
                case "accept" -> {
                    var id=db.inviteClan(p.getUniqueId());if(id.isEmpty()){msg(p,"<red>У тебя нет действующих приглашений.");break;}
                    if(db.acceptInvite(p.getUniqueId(),id.get(),plugin.getConfig().getInt("clan.max-members",20))){msg(p,"<green>Ты вступил в клан!");notifyClan(id.get(),"<green>"+p.getName()+" присоединился к клану.");}else msg(p,"<red>Не получилось вступить: возможно, ты уже в клане или мест нет.");
                }
                case "deny" -> {db.denyInvite(p.getUniqueId());msg(p,"<gray>Приглашения отклонены.");}
                case "leave" -> {
                    var c=db.clanByPlayer(p.getUniqueId());if(c.isEmpty()){msg(p,"<red>Ты не состоишь в клане.");break;}
                    if(c.get().owner().equals(p.getUniqueId())){msg(p,"<red>Основатель не может выйти. Используй /clan disband.");break;}
                    db.removeMember(p.getUniqueId());msg(p,"<yellow>Ты покинул клан.");notifyClan(c.get().id(),"<gray>"+p.getName()+" покинул клан.");
                }
                case "disband" -> {
                    var c=db.clanByPlayer(p.getUniqueId());if(c.isEmpty()||!c.get().owner().equals(p.getUniqueId())){msg(p,"<red>Расформировать клан может только основатель.");break;}
                    notifyClan(c.get().id(),"<red>Клан расформирован.");db.disband(c.get().id());msg(p,"<yellow>Клан расформирован.");
                }
                case "members" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElse(null);if(c==null){msg(p,"<red>Ты не в клане.");break;}
                    msg(p,"<gradient:#00E5FF:#9B5CFF><bold>Участники "+c.name()+"</bold></gradient>");
                    for(var m:db.members(c.id())){OfflinePlayer op=Bukkit.getOfflinePlayer(m.uuid());msg(p,"<white>"+(op.getName()==null?m.uuid().toString():op.getName())+" <gray>— "+rankName(m.rank()));}
                }
                case "kick" -> {
                    if(a.length<2){msg(p,"<red>/clan kick [игрок]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав.");break;}
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();OfflinePlayer t=target(a[1]);var tc=db.clanByPlayer(t.getUniqueId());
                    if(tc.isEmpty()||tc.get().id()!=c.id()||t.getUniqueId().equals(c.owner())){msg(p,"<red>Игрок не состоит в твоём клане или это основатель.");break;}
                    String tr=db.rank(t.getUniqueId());if(!canManage(p,tr)){msg(p,"<red>Нельзя исключить участника с таким рангом.");break;}
                    db.removeMember(t.getUniqueId());notifyClan(c.id(),"<gray>"+(t.getName()==null?a[1]:t.getName())+" исключён из клана.");msg(p,"<green>Игрок исключён из клана.");if(t.isOnline())t.getPlayer().sendMessage(MM.deserialize("<red>Тебя исключили из клана."));
                }
                case "rank" -> {
                    if(a.length<3){msg(p,"<red>/clan rank [игрок] [fighter|helper|guardian|deputy|member]");break;}
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();OfflinePlayer t=target(a[1]);var tc=db.clanByPlayer(t.getUniqueId());
                    String wanted=normalizeRank(a[2]);if(tc.isEmpty()||tc.get().id()!=c.id()||wanted==null){msg(p,"<red>Проверь игрока и ранг.");break;}
                    if(wanted.equals("DEPUTY")&&!has(p,"FOUNDER")||wanted.equals("GUARDIAN")&&!has(p,"FOUNDER","DEPUTY")||!wanted.equals("DEPUTY")&&!wanted.equals("GUARDIAN")&&!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>У тебя нет прав на этот ранг.");break;}
                    if(t.getUniqueId().equals(c.owner())){msg(p,"<red>Ранг основателя нельзя изменить этой командой.");break;}
                    if(!canManage(p,db.rank(t.getUniqueId()))){msg(p,"<red>Нельзя менять ранг этого игрока.");break;}
                    db.setRank(t.getUniqueId(),wanted);msg(p,"<green>Ранг обновлён.");
                }

                case "promote","demote" -> {
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Менять ранги могут только основатель, заместитель и гвардиан.");break;}
                    if(a.length<2){msg(p,"<red>/clan "+a[0]+" [игрок]");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    OfflinePlayer targetPlayer=target(a[1]);var targetClan=db.clanByPlayer(targetPlayer.getUniqueId());
                    if(targetClan.isEmpty()||targetClan.get().id()!=own.id()){msg(p,"<red>Игрок не состоит в твоём клане.");break;}
                    String current=db.rank(targetPlayer.getUniqueId());
                    List<String> ladder=List.of("MEMBER","HELPER","FIGHTER","GUARDIAN","DEPUTY");
                    int index=ladder.indexOf(current);int nextIndex=index+(a[0].equalsIgnoreCase("promote")?1:-1);
                    if(index<0||nextIndex<0||nextIndex>=ladder.size()){msg(p,"<red>Дальше изменить ранг нельзя.");break;}
                    String next=ladder.get(nextIndex);
                    if(!canManage(p,current)||!canManage(p,next)||(next.equals("DEPUTY")&&!has(p,"FOUNDER"))||(next.equals("GUARDIAN")&&!has(p,"FOUNDER","DEPUTY"))){
                        msg(p,"<red>У тебя нет прав менять ранг этого игрока.");break;
                    }
                    db.setRank(targetPlayer.getUniqueId(),next);msg(p,"<green>Новый ранг игрока: "+rankName(next)+".");
                    if(targetPlayer.isOnline())targetPlayer.getPlayer().sendMessage(MM.deserialize("<gradient:#00E5FF:#9B5CFF>CLANS</gradient> <gray>Твой ранг изменён: "+rankName(next)+"."));
                }
                case "setname" -> {
                    if(a.length<2){msg(p,"<red>/clan setname [новое название]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав менять название.");break;}
                    String n=a[1];int max=plugin.getConfig().getInt("clan.max-name-length",16);
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    if(!n.matches("[A-Za-zА-Яа-яЁё0-9_]+")||n.length()>max||(db.clanNameExists(n)&&!c.name().equalsIgnoreCase(n))){msg(p,"<red>Название некорректно или уже занято.");break;}
                    db.renameClan(c.id(),n);msg(p,"<green>Название клана изменено на <gradient:#00E5FF:#9B5CFF>"+n+"</gradient>.");
                }
                case "leader" -> {
                    if(a.length<2){msg(p,"<red>/clan leader [игрок]");break;}
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    if(!c.owner().equals(p.getUniqueId())){msg(p,"<red>Передать лидерство может только основатель.");break;}
                    OfflinePlayer next=target(a[1]);var nc=db.clanByPlayer(next.getUniqueId());
                    if(nc.isEmpty()||nc.get().id()!=c.id()){msg(p,"<red>Новый лидер должен состоять в твоём клане.");break;}
                    db.transferLeader(c.id(),next.getUniqueId(),p.getUniqueId());msg(p,"<green>Лидерство передано.");
                }
                case "setdesc" -> {
                    if(a.length<2){msg(p,"<red>/clan setdesc [описание]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав.");break;}
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();db.setDescription(c.id(),String.join(" ",Arrays.copyOfRange(a,1,a.length)));msg(p,"<green>Описание обновлено.");
                }
                case "deposit","withdraw" -> {
                    if(a.length<2){msg(p,"<red>/clan "+a[0]+" [сумма]");break;}
                    double amount;try{amount=Double.parseDouble(a[1]);}catch(NumberFormatException ex){msg(p,"<red>Укажи число.");break;}
                    if(!Double.isFinite(amount)||amount<=0){msg(p,"<red>Сумма должна быть больше нуля.");break;}
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    if(!economy.available()){msg(p,"<red>EconomySMP сейчас недоступен.");break;}
                    if(a[0].equalsIgnoreCase("deposit")){
                        if(!economy.withdraw(p,amount)){msg(p,"<red>Не хватает монет.");break;}
                        if(!db.changeBank(c.id(),amount)){economy.deposit(p,amount);msg(p,"<red>Не удалось пополнить банк.");break;}
                        msg(p,"<green>В банк внесено "+(long)amount+" монет.");
                    }else{
                        if(!has(p,"FOUNDER","DEPUTY")){msg(p,"<red>Снимать деньги могут только основатель и заместитель.");break;}
                        if(!db.changeBank(c.id(),-amount)){msg(p,"<red>В банке недостаточно средств.");break;}
                        try{economy.deposit(p,amount);msg(p,"<green>Из банка снято "+(long)amount+" монет.");}
                        catch(Exception ex){db.changeBank(c.id(),amount);throw ex;}
                    }
                }

                case "stats","kills","deaths" -> {
                    OfflinePlayer targetPlayer=a.length>1?target(a[1]):p;
                    var stats=db.playerStats(targetPlayer.getUniqueId());
                    msg(p,"<gradient:#00E5FF:#9B5CFF><bold>Статистика "+(targetPlayer.getName()==null?"игрока":targetPlayer.getName())+"</bold></gradient>");
                    if(a[0].equalsIgnoreCase("deaths"))msg(p,"<gray>Смерти: <red>"+stats.deaths());else if(a[0].equalsIgnoreCase("kills"))msg(p,"<gray>Убийства: <green>"+stats.kills());else msg(p,"<gray>Убийства: <green>"+stats.kills()+"</green>  <gray>Смерти: <red>"+stats.deaths());
                    msg(p,"<gray>K/D: <white>"+(stats.deaths()==0?stats.kills():String.format(Locale.US,"%.2f",(double)stats.kills()/stats.deaths())));
                }
                case "wars" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    var wars=db.activeWarsForClan(c.id());
                    msg(p,"<gradient:#00E5FF:#9B5CFF><bold>Войны клана</bold></gradient>");
                    if(wars.isEmpty())msg(p,"<gray>Активных войн и заявок нет.");
                    for(String w:wars){String[] parts=w.split("\\|",2);msg(p,"<white>"+parts[0]+" <gray>— "+(parts[1].equals("ACTIVE")?"<red>идёт война":parts[1].equals("INCOMING")?"<yellow>входящий вызов — /clan waraccept "+parts[0]+" или /clan wardeny "+parts[0]:"<gray>ожидает ответа от соперника"));}
                }
                case "banklog" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();msg(p,"<gradient:#00E5FF:#9B5CFF><bold>История банка</bold></gradient>");
                    var entries=db.bankLog(c.id(),10);if(entries.isEmpty())msg(p,"<gray>Операций пока нет.");
                    for(var entry:entries){String sign=entry.amount()>0?"+":"";msg(p,"<gray>"+java.time.Instant.ofEpochMilli(entry.createdAt())+" <white>"+sign+String.format(Locale.US,"%.2f",entry.amount()));}
                }
                case "bank" -> {var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();msg(p,"<white>Банк клана: <green>"+String.format(Locale.US,"%.2f",c.bank())+" монет");}
                case "war" -> {
                    if(a.length<2){msg(p,"<red>/clan war [название клана]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав объявлять войну.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();var enemy=db.clanByName(a[1]).orElse(null);
                    if(enemy==null||enemy.id()==own.id()){msg(p,"<red>Такого клана нет.");break;}
                    if(db.isAllied(own.id(),enemy.id())){msg(p,"<red>Сначала расторгните союз командой /clan ally remove "+enemy.name()+".");break;}
                    if(db.declareWar(own.id(),enemy.id())){msg(p,"<yellow>Заявка на войну отправлена клану "+enemy.name()+".");notifyClan(enemy.id(),"<yellow>Клан "+own.name()+" предлагает начать войну. Ответ: /clan waraccept "+own.name()+" или /clan wardeny "+own.name()+".");}else msg(p,"<red>Между кланами уже есть активная или ожидающая война.");
                }

                case "waraccept" -> {
                    if(a.length<2){msg(p,"<red>/clan waraccept [клан]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();var other=db.clanByName(a[1]).orElse(null);
                    if(other!=null&&db.isAllied(own.id(),other.id())){msg(p,"<red>Нельзя начать войну с союзным кланом. Сначала расторгните союз.");break;}
                    if(other==null||!db.acceptWar(own.id(),other.id()))msg(p,"<red>Нет ожидающей заявки от этого клана.");
                    else {msg(p,"<yellow>Война с "+other.name()+" началась.");notifyClan(other.id(),"<red>Клан "+own.name()+" принял вызов. Война началась!");notifyClan(own.id(),"<red>Война с кланом "+other.name()+" началась!");}
                }
                case "wardeny" -> {
                    if(a.length<2){msg(p,"<red>/clan wardeny [клан]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();var other=db.clanByName(a[1]).orElse(null);
                    if(other==null||!db.denyWar(own.id(),other.id()))msg(p,"<red>Нет ожидающей заявки от этого клана.");
                    else {msg(p,"<gray>Заявка на войну отклонена.");notifyClan(other.id(),"<gray>Клан "+own.name()+" отклонил заявку на войну.");}
                }
                case "endwar" -> {if(!has(p,"FOUNDER","DEPUTY")){msg(p,"<red>Нет прав.");break;}var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();var ongoing=db.activeWarsForClan(c.id());db.endWars(c.id());for(String entry:ongoing){String[] parts=entry.split("\\|",2);db.clanByName(parts[0]).ifPresent(other->{try{notifyClan(other.id(),"<gray>Клан "+c.name()+" завершил войну.");}catch(Exception ignored){}});}msg(p,"<green>Все войны клана завершены.");}
                case "territory" -> {
                    if(a.length<2){msg(p,"<gray>Территория: /clan territory pos1, pos2, claim или expand.");break;}
                    if(a[1].equalsIgnoreCase("pos1")||a[1].equalsIgnoreCase("pos2")){
                        org.bukkit.Location[] pair=selections.computeIfAbsent(p.getUniqueId(),k->new org.bukkit.Location[2]);
                        pair[a[1].equalsIgnoreCase("pos1")?0:1]=p.getLocation().getBlock().getLocation();
                        msg(p,"<green>Точка "+(a[1].equalsIgnoreCase("pos1")?"1":"2")+" отмечена: <white>"+pair[a[1].equalsIgnoreCase("pos1")?0:1].getBlockX()+", "+pair[a[1].equalsIgnoreCase("pos1")?0:1].getBlockY()+", "+pair[a[1].equalsIgnoreCase("pos1")?0:1].getBlockZ());
                    } else if(a[1].equalsIgnoreCase("claim")){
                        if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав захватывать территорию.");break;}
                        org.bukkit.Location[] pair=selections.get(p.getUniqueId());
                        if(pair==null||pair[0]==null||pair[1]==null){msg(p,"<red>Сначала отметь pos1 и pos2.");break;}
                        if(!pair[0].getWorld().equals(pair[1].getWorld())){msg(p,"<red>Точки должны быть в одном мире.");break;}
                        var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                        if(db.territories().stream().anyMatch(t->t.clanId()==c.id())){
                            msg(p,"<red>У клана уже есть территория. Для её увеличения используй /clan territory expand.");
                            break;
                        }
                        long volume=(long)(Math.abs(pair[0].getBlockX()-pair[1].getBlockX())+1)*(Math.abs(pair[0].getBlockZ()-pair[1].getBlockZ())+1);
                        long limit=plugin.getConfig().getLong("territory.max-chunk-area",256);
                        if(volume>limit){msg(p,"<red>Слишком большая территория. Лимит площади: "+limit+" блоков.");break;}
                        boolean overlap=false;
                        for(var t:db.territories()){
                            if(t.clanId()==c.id())continue;
                            if(t.world().equals(pair[0].getWorld().getName())
                                &&Math.min(pair[0].getBlockX(),pair[1].getBlockX())<=Math.max(t.x1(),t.x2())&&Math.max(pair[0].getBlockX(),pair[1].getBlockX())>=Math.min(t.x1(),t.x2())
                                &&Math.min(pair[0].getBlockZ(),pair[1].getBlockZ())<=Math.max(t.z1(),t.z2())&&Math.max(pair[0].getBlockZ(),pair[1].getBlockZ())>=Math.min(t.z1(),t.z2())){overlap=true;break;}
                        }
                        if(overlap){msg(p,"<red>Эта территория пересекается с чужой.");break;}
                        db.saveTerritory(c.id(),pair[0].getWorld().getName(),pair[0].getBlockX(),pair[0].getBlockY(),pair[0].getBlockZ(),pair[1].getBlockX(),pair[1].getBlockY(),pair[1].getBlockZ());
                        msg(p,"<green>Территория клана сохранена.");
                    } else if(a[1].equalsIgnoreCase("expand")){
                        if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Нет прав расширять территорию.");break;}
                        var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                        int maxExp=plugin.getConfig().getInt("territory.max-expansions",5);
                        int blocks=plugin.getConfig().getInt("territory.expansion-blocks",16);
                        double cost=plugin.getConfig().getDouble("territory.expansion-cost",5000);
                        if(db.expandTerritory(c.id(),blocks,maxExp,cost))msg(p,"<green>Территория расширена на "+blocks+" блоков со всех сторон. Списано "+(long)cost+" из банка.");
                        else msg(p,"<red>Не удалось расширить: нет территории, средств или достигнут лимит.");
                    } else msg(p,"<red>Используй pos1, pos2, claim или expand.");
                }
                case "telegram" -> {
                    if(a.length<2||(!a[1].equalsIgnoreCase("link")&&!a[1].equalsIgnoreCase("unlink"))){msg(p,"<red>/clan telegram link|unlink");break;}
                    if(a[1].equalsIgnoreCase("unlink")){msg(p,"<gray>Чтобы отвязать Telegram, отправь боту /unlink.");break;}
                    if(telegram==null){msg(p,"<red>Telegram-бот сейчас не включён.");break;}
                    if(db.clanByPlayer(p.getUniqueId()).isEmpty()){msg(p,"<red>Сначала вступи в клан.");break;}
                    String code=db.createTelegramCode(p.getUniqueId());
                    msg(p,"<green>Код привязки: <gradient:#00E5FF:#9B5CFF><bold>"+code+"</bold></gradient>");
                    msg(p,"<gray>Отправь боту сообщение: <white>/link "+code);
                    msg(p,"<gray>Код действует 10 минут.");
                }
                case "tag" -> {
                    if(a.length<2){msg(p,"<gray>Использование: /clan tag set <ABCDE>, /clan tag gradient <#RRGGBB> <#RRGGBB>, /clan tag clear");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    if(!has(p,"FOUNDER","DEPUTY")){msg(p,"<red>Устанавливать тег и его цвета могут только Основатель и Заместитель.");break;}
                    switch(a[1].toLowerCase(Locale.ROOT)){
                        case "set" -> {
                            if(a.length!=3||!a[2].matches("[A-Za-zА-Яа-яЁё0-9]{5}")){msg(p,"<red>Тег должен состоять ровно из 5 букв или цифр. Пример: /clan tag set DRAGO");break;}
                            try{db.setClanTag(own.id(),a[2]);msg(p,"<green>Тег клана установлен: <aqua>"+a[2]);}
                            catch(SQLException ex){msg(p,"<red>Этот тег уже занят другим кланом.");}
                        }
                        case "gradient" -> {
                            if(a.length!=4||!a[2].matches("#[A-Fa-f0-9]{6}")||!a[3].matches("#[A-Fa-f0-9]{6}")){msg(p,"<red>Укажи два HEX-цвета: /clan tag gradient #00E5FF #9B5CFF");break;}
                            db.setClanTagGradient(own.id(),a[2].toUpperCase(Locale.ROOT),a[3].toUpperCase(Locale.ROOT));
                            msg(p,"<green>Градиент тега обновлён.");
                        }
                        case "clear" -> {db.clearClanTag(own.id());msg(p,"<yellow>Тег клана удалён.");}
                        default -> msg(p,"<gray>Использование: /clan tag set <ABCDE>, /clan tag gradient <#RRGGBB> <#RRGGBB>, /clan tag clear");
                    }
                }
                case "pvp" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    if(!has(p,"FOUNDER","DEPUTY")){msg(p,"<red>Менять PvP могут только Основатель и Заместитель.");break;}
                    var state=db.progress(c.id());boolean enabled=!state.pvpEnabled();db.setClanPvp(c.id(),enabled);
                    msg(p,enabled?"<yellow>PvP между соклановцами включено.":"<green>PvP между соклановцами выключено.");
                }
                case "sethome" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    if(!c.owner().equals(p.getUniqueId())){msg(p,"<red>Установить клановый дом может только Основатель.");break;}
                    db.setClanHome(c.id(),p.getLocation());msg(p,"<green>Клановый дом установлен.");
                }
                case "home" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();var h=db.clanHome(c.id());
                    if(h.isEmpty()){msg(p,"<red>Клановый дом ещё не установлен.");break;}
                    var world=Bukkit.getWorld(h.get().world());if(world==null){msg(p,"<red>Мир кланового дома сейчас недоступен.");break;}
                    var destination=new org.bukkit.Location(world,h.get().x(),h.get().y(),h.get().z(),h.get().yaw(),h.get().pitch());
                    var start=p.getLocation().clone();msg(p,"<green>Телепортация через 3 секунды. Не двигайся и не получай урон.");
                    Bukkit.getScheduler().runTaskLater(plugin,()->{
                        if(!p.isOnline())return;
                        if(p.getLocation().getWorld()!=start.getWorld()||p.getLocation().distanceSquared(start)>0.01){msg(p,"<red>Телепортация отменена: ты двигался.");return;}
                        p.teleport(destination);msg(p,"<green>Ты телепортирован в клановый дом.");
                    },60L);
                }
                case "store" -> {
                    var c=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    String rank=db.rank(p.getUniqueId());
                    if(rank==null||!List.of("FOUNDER","DEPUTY","GUARDIAN","FIGHTER").contains(rank)){msg(p,"<red>Хранилищем могут пользоваться ранги Боец и выше.");break;}
                    openStore(p,c.id());
                }
                case "chat" -> {if(db.clanByPlayer(p.getUniqueId()).isEmpty()){msg(p,"<red>Ты не в клане.");break;}boolean enabled=ru.clans.listener.ClanChatListener.toggle(p.getUniqueId());msg(p,enabled?"<green>Чат клана включён. Пиши в общий чат.":"<gray>Чат клана выключен.");}
                case "allies" -> {
                    var own=db.clanByPlayer(p.getUniqueId()).orElse(null);
                    if(own==null){msg(p,"<red>Сначала вступи в клан.");break;}
                    var allies=db.allies(own.id());
                    msg(p,"<gradient:#00E5FF:#9B5CFF><bold>Союзники клана</bold></gradient>");
                    if(allies.isEmpty())msg(p,"<gray>Пока нет заключённых союзов.");
                    for(var ally:allies)msg(p,"<aqua>• "+ally.name()+" <gray>— "+db.members(ally.id()).size()+" участников");
                    var requests=db.incomingAllianceRequests(own.id());
                    if(!requests.isEmpty()){
                        msg(p,"<yellow>Входящие предложения:");
                        for(var request:requests)msg(p,"<white>"+request.name()+" <gray>— /clan ally accept "+request.name()+" или /clan ally deny "+request.name());
                    }
                }
                case "ally" -> {
                    if(a.length<3){msg(p,"<red>/clan ally invite|accept|deny|remove [клан]");break;}
                    if(!has(p,"FOUNDER","DEPUTY","GUARDIAN")){msg(p,"<red>Заключать союзы могут основатель, заместитель и гвардиан.");break;}
                    var own=db.clanByPlayer(p.getUniqueId()).orElseThrow();
                    var other=db.clanByName(a[2]).orElse(null);
                    if(other==null){msg(p,"<red>Клан не найден.");break;}
                    if(other.id()==own.id()){msg(p,"<red>Нельзя заключить союз с собственным кланом.");break;}
                    switch(a[1].toLowerCase(Locale.ROOT)){
                        case "invite" -> {
                            if(db.atWar(own.id(),other.id())){msg(p,"<red>Союз с противником во время войны невозможен.");break;}
                            if(db.isAllied(own.id(),other.id())){msg(p,"<gray>Вы уже союзники.");break;}
                            if(db.requestAlliance(own.id(),other.id())){
                                if(db.isAllied(own.id(),other.id())){
                                    msg(p,"<green>Встречные предложения совпали — союз с "+other.name()+" заключён!");
                                    notifyClan(other.id(),"<green>Союз с кланом "+own.name()+" заключён.");
                                }else{
                                    msg(p,"<green>Предложение союза отправлено клану "+other.name()+".");
                                    notifyClan(other.id(),"<aqua>Клан "+own.name()+" предлагает заключить союз. Ответ: /clan ally accept "+own.name()+" или /clan ally deny "+own.name());
                                }
                            }else msg(p,"<red>Не удалось отправить предложение союза.");
                        }
                        case "accept" -> {
                            if(db.atWar(own.id(),other.id())){msg(p,"<red>Союз нельзя заключить во время войны.");break;}
                            if(db.acceptAlliance(own.id(),other.id())){
                                msg(p,"<green>Союз с кланом "+other.name()+" заключён!");
                                notifyClan(other.id(),"<green>Клан "+own.name()+" принял ваше предложение союза.");
                            }else msg(p,"<red>Входящее предложение от этого клана не найдено.");
                        }
                        case "deny" -> {
                            if(db.denyAlliance(own.id(),other.id())){msg(p,"<gray>Предложение союза отклонено.");notifyClan(other.id(),"<gray>Клан "+own.name()+" отклонил предложение союза.");}
                            else msg(p,"<red>Предложение не найдено.");
                        }
                        case "remove" -> {
                            if(db.removeAlliance(own.id(),other.id())){msg(p,"<yellow>Союз с кланом "+other.name()+" расторгнут.");notifyClan(other.id(),"<yellow>Клан "+own.name()+" расторг союз.");}
                            else msg(p,"<red>Союз с этим кланом не найден.");
                        }
                        default -> msg(p,"<red>Используй invite, accept, deny или remove.");
                    }
                }
                default -> help(p);
            }
        }catch(Exception e){fail(sender,e);}
        return true;
    }

    private void openStore(Player player,long clanId)throws SQLException{
        int level=db.progress(clanId).level();int unlocked=ClanStorage.unlockedStoreSlots(level);
        org.bukkit.inventory.Inventory inv=Bukkit.createInventory(new ClanStoreHolder(clanId),54,MM.deserialize("<gradient:#00E5FF:#9B5CFF><bold>Хранилище клана</bold></gradient>"));
        for(var entry:db.loadStore(clanId).entrySet())if(entry.getKey()<unlocked){
            try{inv.setItem(entry.getKey(),org.bukkit.inventory.ItemStack.deserializeBytes(entry.getValue()));}catch(Exception ex){plugin.getLogger().warning("Не удалось загрузить предмет хранилища: "+ex.getMessage());}
        }
        for(int i=unlocked;i<54;i++){var locked=new org.bukkit.inventory.ItemStack(org.bukkit.Material.GRAY_STAINED_GLASS_PANE);var meta=locked.getItemMeta();meta.displayName(MM.deserialize("<red>Слот закрыт"));meta.lore(List.of(MM.deserialize("<gray>Откроется с развитием клана.")));locked.setItemMeta(meta);inv.setItem(i,locked);}
        player.openInventory(inv);
    }
    public static final class ClanStoreHolder implements org.bukkit.inventory.InventoryHolder{
        private final long clanId;ClanStoreHolder(long id){clanId=id;}public long clanId(){return clanId;}
        @Override public org.bukkit.inventory.Inventory getInventory(){return null;}
    }

    private void notifyClan(long clanId,String text)throws SQLException{
        var component=MM.deserialize(plugin.getConfig().getString("messages.prefix","")+text);
        for(var member:db.members(clanId)){Player online=Bukkit.getPlayer(member.uuid());if(online!=null)online.sendMessage(component);}
        if(telegram!=null)telegram.sendToClan(clanId,text.replaceAll("<[^>]+>",""));
    }
    private boolean canManage(Player actor,String target)throws SQLException{
        String a=db.rank(actor.getUniqueId());int ar=level(a),tr=level(target);return ar<tr;
    }
    private int level(String r){return switch(r==null?"":r){case "FOUNDER"->0;case "DEPUTY"->1;case "GUARDIAN"->2;case "FIGHTER"->3;case "HELPER"->4;default->5;};}
    private String normalizeRank(String r){return switch(r.toLowerCase(Locale.ROOT)){case "deputy"->"DEPUTY";case "guardian"->"GUARDIAN";case "fighter"->"FIGHTER";case "helper"->"HELPER";case "member"->"MEMBER";default->null;};}
    private void showInfo(CommandSender s,ClanStorage.Clan c)throws SQLException{
        if(c==null){msg(s,"<gray>Клан не найден или ты пока без клана.");return;}
        msg(s,"<gradient:#00E5FF:#9B5CFF><bold>"+c.name()+"</bold></gradient> <gray>("+db.members(c.id()).size()+"/"+plugin.getConfig().getInt("clan.max-members",20)+")");
        msg(s,"<gray>Основатель: <white>"+Optional.ofNullable(Bukkit.getOfflinePlayer(c.owner()).getName()).orElse("неизвестно"));
        msg(s,"<gray>Описание: <white>"+(c.description().isBlank()?"не задано":MM.escapeTags(c.description())));
        msg(s,"<gray>Банк: <green>"+String.format(Locale.US,"%.2f",c.bank()));
        var progress=db.progress(c.id());msg(s,"<gray>Уровень: <aqua>"+progress.level()+" <gray>(XP "+progress.xp()+"/"+(progress.level()*1000)+")");msg(s,"<gray>Лимит участников: <white>"+db.members(c.id()).size()+"/"+ClanStorage.memberLimit(progress.level()));msg(s,"<gray>Хранилище: <white>"+ClanStorage.unlockedStoreSlots(progress.level())+"/54 слотов");
    }
    private void listTop(CommandSender s){try{msg(s,"<gradient:#00E5FF:#9B5CFF><bold>Топ кланов по составу</bold></gradient>");int i=1;for(var c:db.topClans(10))msg(s,"<white>"+(i++)+". "+c.name()+" <gray>— "+db.members(c.id()).size()+" участников, банк "+String.format(Locale.US,"%.0f",c.bank()));}catch(Exception e){fail(s,e);}}
    private void listTopDeaths(CommandSender s){try{msg(s,"<gradient:#00E5FF:#9B5CFF><bold>Топ смертей</bold></gradient>");int i=1;for(var row:db.topDeaths(10)){String name=Optional.ofNullable(Bukkit.getOfflinePlayer(row.getKey()).getName()).orElse(row.getKey().toString().substring(0,8));msg(s,"<white>"+(i++)+". "+name+" <gray>— "+row.getValue());}}catch(Exception e){fail(s,e);}}
    private void listTopWars(CommandSender s){try{msg(s,"<gradient:#00E5FF:#9B5CFF><bold>Топ кланов по войнам</bold></gradient>");int i=1;for(var row:db.topWarClans(10))msg(s,"<white>"+(i++)+". "+row.clan().name()+" <gray>— "+row.wars());}catch(Exception e){fail(s,e);}}
    private void listTopBank(CommandSender s){try{msg(s,"<gradient:#00E5FF:#9B5CFF><bold>Топ банков кланов</bold></gradient>");int i=1;for(var c:db.topBankClans(10))msg(s,"<white>"+(i++)+". "+c.name()+" <gray>— "+String.format(Locale.US,"%.2f",c.bank()));}catch(Exception e){fail(s,e);}}
    private void listTopKills(CommandSender s){try{msg(s,"<gradient:#00E5FF:#9B5CFF><bold>Топ убийц</bold></gradient>");int i=1;for(var row:db.topKillers(10)){String name=Optional.ofNullable(Bukkit.getOfflinePlayer(row.getKey()).getName()).orElse(row.getKey().toString().substring(0,8));msg(s,"<white>"+(i++)+". "+name+" <gray>— "+row.getValue());}}catch(Exception e){fail(s,e);}}
    private void fail(CommandSender s,Exception e){plugin.getLogger().warning("Clan command: "+e.getMessage());msg(s,"<red>Не получилось выполнить команду. Проверь консоль.");}
    private void help(CommandSender s){msg(s,"<gradient:#00E5FF:#9B5CFF><bold>Команды Clans</bold></gradient>");
        for(String line:List.of("/clan create [название]","/clan info [клан]","/clan list","/clan invite [игрок]","/clan apply [клан]","/clan applications","/clan approve [игрок]","/clan reject [игрок]","/clan accept","/clan deny","/clan leave","/clan disband","/clan members","/clan kick [игрок]","/clan rank [игрок] [ранг]","/clan promote [игрок]","/clan demote [игрок]","/clan setdesc [текст]","/clan bank","/clan banklog","/clan stats [игрок]","/clan kills [игрок]","/clan deaths [игрок]","/clan top [kills|deaths|wars|money]","/clan wars","/clan deposit [сумма]","/clan withdraw [сумма]","/clan war [клан]","/clan endwar","/clan territory pos1|pos2|claim|expand","/clan telegram link|unlink","/clan setname [имя]","/clan leader [игрок]","/clan waraccept [клан]","/clan wardeny [клан]","/clan chat","/clan tag set [5 символов]","/clan tag gradient [HEX1] [HEX2]","/clan tag clear","/clan pvp","/clan store","/clan sethome","/clan home","/clan allies","/clan ally invite|accept|deny|remove [клан]"))msg(s,"<aqua>"+line);
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if(sender instanceof Player player&&!allowedWorld(player))return Collections.emptyList();
        if(args.length==1)return List.of("help","create","info","list","top","invite","apply","applications","approve","reject","accept","deny","leave","disband","members","kick","rank","promote","demote","leader","setdesc","setname","bank","banklog","stats","kills","deaths","wars","deposit","withdraw","war","waraccept","wardeny","endwar","territory","telegram","chat","pvp","store","sethome","home","tag","ally","allies")
            .stream().filter(x->x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if(!(sender instanceof Player player))return Collections.emptyList();
        try{
            if(args.length==2){
                String sub=args[0].toLowerCase(Locale.ROOT);
                if(List.of("kick","rank","promote","demote","leader","approve","reject").contains(sub)){
                    var clan=db.clanByPlayer(player.getUniqueId());if(clan.isEmpty())return Collections.emptyList();
                    return db.members(clan.get().id()).stream().map(m->Bukkit.getOfflinePlayer(m.uuid()).getName()).filter(Objects::nonNull)
                        .filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
                }
                if(List.of("info","war","waraccept","wardeny","apply").contains(sub))
                    return db.listClanNames().stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
                if(sub.equals("invite"))return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
                if(sub.equals("ally")&&args.length==2)return List.of("invite","accept","deny","remove").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
                if(sub.equals("tag"))return List.of("set","gradient","clear").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
                if(sub.equals("telegram"))return List.of("link","unlink").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
                if(sub.equals("territory"))return List.of("pos1","pos2","claim","expand").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            if(args.length==3&&args[0].equalsIgnoreCase("tag")&&args[1].equalsIgnoreCase("set"))return List.of("ABCDE").stream().filter(x->x.startsWith(args[2].toUpperCase(Locale.ROOT))).toList();
            if(args.length==3&&args[0].equalsIgnoreCase("ally"))return db.listClanNames().stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&args[0].equalsIgnoreCase("rank"))return List.of("fighter","helper","guardian","deputy","member").stream().filter(x->x.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        }catch(Exception ignored){}
        return Collections.emptyList();
    }
}