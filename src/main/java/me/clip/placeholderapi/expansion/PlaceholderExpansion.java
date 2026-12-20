package me.clip.placeholderapi.expansion;

import org.bukkit.OfflinePlayer;

/**
 * Compile-time stub only (excluded from the built jar). The real class is provided at
 * runtime by the PlaceholderAPI plugin.
 */
public abstract class PlaceholderExpansion {
    public abstract String getIdentifier();

    public abstract String getAuthor();

    public abstract String getVersion();

    public boolean persist() {
        return false;
    }

    public boolean canRegister() {
        return true;
    }

    public boolean register() {
        return false;
    }

    public boolean unregister() {
        return false;
    }

    public String onRequest(OfflinePlayer player, String params) {
        return null;
    }
}
