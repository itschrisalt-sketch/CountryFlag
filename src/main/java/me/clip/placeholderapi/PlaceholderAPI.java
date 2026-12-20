package me.clip.placeholderapi;

import org.bukkit.OfflinePlayer;

/**
 * Compile-time stub only (excluded from the built jar). The real class is provided at
 * runtime by the PlaceholderAPI plugin. Exists so the build does not depend on the
 * PlaceholderAPI maven repository, which is often down.
 */
public final class PlaceholderAPI {
    private PlaceholderAPI() {}

    public static String setPlaceholders(OfflinePlayer player, String text) {
        return text;
    }
}
