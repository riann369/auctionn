/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.Location
 *  org.bukkit.World
 *  org.bukkit.configuration.file.FileConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.entity.PlayerDeathEvent
 *  org.bukkit.event.player.PlayerRespawnEvent
 */
package dev.acauction.smp;

import dev.acauction.AuctionPlugin;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class SmpSpawnManager
implements Listener {
    private static final String PATH = "smp-spawn";
    private final AuctionPlugin plugin;
    private final Map<UUID, UUID> deathWorlds = new ConcurrentHashMap<UUID, UUID>();

    public SmpSpawnManager(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    public void set(Player player) {
        Location location = player.getLocation();
        World world = location.getWorld();
        if (world == null) {
            throw new IllegalStateException("Player world is not available");
        }
        FileConfiguration config = this.plugin.getConfig();
        config.set("smp-spawn.world-name", (Object)world.getName());
        config.set("smp-spawn.world-uuid", (Object)world.getUID().toString());
        config.set("smp-spawn.x", (Object)location.getX());
        config.set("smp-spawn.y", (Object)location.getY());
        config.set("smp-spawn.z", (Object)location.getZ());
        config.set("smp-spawn.yaw", (Object)Float.valueOf(location.getYaw()));
        config.set("smp-spawn.pitch", (Object)Float.valueOf(location.getPitch()));
        this.plugin.saveConfig();
    }

    public boolean isConfigured() {
        return this.plugin.getConfig().getString("smp-spawn.world-uuid") != null;
    }

    public Location getSpawn() {
        String worldName;
        FileConfiguration config = this.plugin.getConfig();
        String uuidText = config.getString("smp-spawn.world-uuid");
        World world = null;
        if (uuidText != null) {
            try {
                world = Bukkit.getWorld((UUID)UUID.fromString(uuidText));
            }
            catch (IllegalArgumentException illegalArgumentException) {
                // empty catch block
            }
        }
        if (world == null && (worldName = config.getString("smp-spawn.world-name")) != null) {
            world = Bukkit.getWorld((String)worldName);
        }
        if (world == null) {
            return null;
        }
        return new Location(world, config.getDouble("smp-spawn.x"), config.getDouble("smp-spawn.y"), config.getDouble("smp-spawn.z"), (float)config.getDouble("smp-spawn.yaw"), (float)config.getDouble("smp-spawn.pitch"));
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        this.deathWorlds.put(event.getEntity().getUniqueId(), event.getEntity().getWorld().getUID());
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        UUID deathWorld = this.deathWorlds.remove(event.getPlayer().getUniqueId());
        if (deathWorld == null) {
            return;
        }
        String configuredWorld = this.plugin.getConfig().getString("smp-spawn.world-uuid");
        if (configuredWorld == null || !deathWorld.toString().equals(configuredWorld)) {
            return;
        }
        Location spawn = this.getSpawn();
        if (spawn == null) {
            this.plugin.getLogger().warning("\u0422\u043e\u0447\u043a\u0430 SMP-\u0441\u043f\u0430\u0432\u043d\u0430 \u043d\u0430\u0441\u0442\u0440\u043e\u0435\u043d\u0430, \u043d\u043e \u0435\u0451 \u043c\u0438\u0440 \u043d\u0435 \u0437\u0430\u0433\u0440\u0443\u0436\u0435\u043d. \u041f\u0440\u043e\u0432\u0435\u0440\u044c\u0442\u0435 smp-spawn.world-name.");
            return;
        }
        event.setRespawnLocation(spawn);
    }
}

