package ru.clans.telegram;

import com.google.gson.*;
import org.bukkit.Bukkit;
import ru.riann369.smp.UnifiedSMPPlugin;
import ru.clans.storage.ClanStorage;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TelegramBot implements AutoCloseable {
    private final UnifiedSMPPlugin plugin; private final ClanStorage storage; private final String token;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ExecutorService executor=Executors.newFixedThreadPool(2);
    private final AtomicBoolean running=new AtomicBoolean(false);
    private final Gson gson=new Gson(); private volatile long offset=0;
    public TelegramBot(UnifiedSMPPlugin plugin,ClanStorage storage,String token){this.plugin=plugin;this.storage=storage;this.token=token;}
    private String api(){return "https://api.telegram.org/bot"+token+"/";}
    public void start(){if(running.compareAndSet(false,true))executor.submit(this::pollLoop);}
    private void pollLoop(){
        while(running.get()){
            try{
                HttpRequest req=HttpRequest.newBuilder(URI.create(api()+"getUpdates?timeout=25&offset="+offset))
                    .timeout(Duration.ofSeconds(35)).GET().build();
                HttpResponse<String> res=http.send(req,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                JsonObject root=JsonParser.parseString(res.body()).getAsJsonObject();
                if(!root.get("ok").getAsBoolean()){Thread.sleep(3000);continue;}
                JsonArray updates=root.getAsJsonArray("result");
                for(JsonElement el:updates){
                    JsonObject update=el.getAsJsonObject();offset=Math.max(offset,update.get("update_id").getAsLong()+1);
                    if(!update.has("message"))continue;
                    JsonObject message=update.getAsJsonObject("message");
                    if(!message.has("text")||!message.has("chat"))continue;
                    String text=message.get("text").getAsString().trim();
                    String chatId=message.getAsJsonObject("chat").get("id").getAsString();
                    if(text.equalsIgnoreCase("/unlink")){
                        try{storage.unlinkTelegramChat(chatId);sendMessage(chatId,"Привязка Telegram удалена.");}
                        catch(Exception e){plugin.getLogger().warning("Telegram unlink: "+e.getMessage());}
                    }else if(text.toLowerCase().startsWith("/link ")){
                        if(!message.getAsJsonObject("chat").has("type")||!message.getAsJsonObject("chat").get("type").getAsString().equals("private")){
                            sendMessage(chatId,"Привязать можно только личный чат с ботом.");continue;
                        }
                        String code=text.substring(6).trim();
                        try{
                            var linked=storage.consumeTelegramCode(code,chatId);
                            if(linked.isPresent())sendMessage(chatId,"Готово! Telegram привязан к Minecraft-аккаунту. Теперь сюда будут приходить уведомления твоего клана.");
                            else sendMessage(chatId,"Код не найден или уже истёк. Создай новый: /clan telegram link");
                        }catch(Exception e){plugin.getLogger().warning("Telegram link: "+e.getMessage());}
                    }else if(text.equalsIgnoreCase("/start"))sendMessage(chatId,"Привет! Чтобы привязать аккаунт, выполни на сервере /clan telegram link, затем отправь сюда /link КОД. Для отвязки напиши /unlink.");
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();break;}
            catch(Exception e){if(running.get())plugin.getLogger().warning("Telegram polling: "+e.getMessage());try{Thread.sleep(3000);}catch(InterruptedException x){Thread.currentThread().interrupt();break;}}
        }
    }
    public void sendToClan(long clanId,String message){
        try{for(String chatId:storage.telegramChatsForClan(clanId))sendMessage(chatId,message);}
        catch(Exception e){plugin.getLogger().warning("Telegram notification: "+e.getMessage());}
    }
    private void sendMessage(String chatId,String text){
        executor.submit(()->{
            try{
                JsonObject body=new JsonObject();body.addProperty("chat_id",chatId);body.addProperty("text",text);
                HttpRequest req=HttpRequest.newBuilder(URI.create(api()+"sendMessage"))
                    .header("Content-Type","application/json").timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body),StandardCharsets.UTF_8)).build();
                http.send(req,HttpResponse.BodyHandlers.discarding());
            }catch(Exception e){if(running.get())plugin.getLogger().warning("Telegram send: "+e.getMessage());}
        });
    }
    @Override public void close(){running.set(false);executor.shutdownNow();}
}