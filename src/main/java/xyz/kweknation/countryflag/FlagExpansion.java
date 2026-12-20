package xyz.kweknation.countryflag;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.Locale;

/** %countryflag_glyph%, %countryflag_code%, %countryflag_name% */
public final class FlagExpansion extends PlaceholderExpansion {

    private final CountryFlagPlugin plugin;

    FlagExpansion(CountryFlagPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "countryflag";
    }

    @Override
    public String getAuthor() {
        return "KwekNation";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) {
            return "";
        }
        String code = plugin.geo().get(player.getUniqueId());
        switch (params.toLowerCase(Locale.ROOT)) {
            case "glyph":
                return glyph(player, code);
            case "code":
                return code == null ? "??" : code;
            case "name":
                if (code == null) {
                    return "Unknown";
                }
                String n = Locale.of("", code).getDisplayCountry(Locale.ENGLISH);
                return n.isEmpty() ? code : n;
            default:
                return null;
        }
    }

    private String glyph(OfflinePlayer player, String code) {
        if (code == null && !plugin.getConfig().getBoolean("unknown-when-missing", true)) {
            return "";
        }
        String template = plugin.getConfig().getString("glyph-placeholder", "%nexo_flag_{code}%");
        String out = PlaceholderAPI.setPlaceholders(player, template.replace("{code}", plugin.flagId(code)));
        // If Nexo isn't loaded the placeholder stays unparsed - show nothing instead of raw text.
        return out.indexOf('%') >= 0 ? "" : out;
    }
}
