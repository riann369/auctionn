package ru.clans.placeholder;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.OfflinePlayer;
import ru.riann369.smp.UnifiedSMPPlugin;
import ru.clans.storage.ClanStorage;

public final class ClansExpansion extends PlaceholderExpansion {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private final UnifiedSMPPlugin plugin;
    private final ClanStorage storage;

    public ClansExpansion(UnifiedSMPPlugin plugin, ClanStorage storage) { this.plugin = plugin; this.storage = storage; }
    @Override public String getIdentifier() { return "clans"; }
    @Override public String getAuthor() { return "riann369"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        try {
            var clan = storage.clanByPlayer(player.getUniqueId());
            if (clan.isEmpty()) return "";
            if (params.equalsIgnoreCase("name")) return clan.get().name();
            var tag = storage.clanTag(clan.get().id());
            if (tag.isEmpty()) return "";
            String plain = MM.escapeTags(tag.get().tag());
            String gradient = "<gradient:" + tag.get().gradientStart() + ":" + tag.get().gradientEnd() + ">";
            return switch (params.toLowerCase(java.util.Locale.ROOT)) {
                case "tag_plain" -> tag.get().tag();
                case "tag" -> LEGACY.serialize(MM.deserialize(gradient + plain + "</gradient>"));
                case "prefix" -> LEGACY.serialize(MM.deserialize(gradient + "[" + plain + "]</gradient> <reset>"));
                default -> null;
            };
        } catch (Exception ex) {
            plugin.getLogger().warning("PlaceholderAPI clans expansion: " + ex.getMessage());
            return "";
        }
    }
}