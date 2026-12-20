package xyz.kweknation.countryflag;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class CountryFlagPlugin extends JavaPlugin implements Listener, TabExecutor {

    private static final String PREFIX = ChatColor.GOLD + "[CountryFlag] " + ChatColor.GRAY;

    private GeoService geo;
    private FlagExpansion expansion;
    private volatile Set<String> supported = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        geo = new GeoService(this);
        geo.load();

        expansion = new FlagExpansion(this);
        expansion.register();

        getServer().getPluginManager().registerEvents(this, this);

        PluginCommand cmd = getCommand("countryflag");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            geo.resolve(p);
        }
        getLogger().info("CountryFlag enabled. Placeholders: %countryflag_glyph%, %countryflag_code%, %countryflag_name%");
    }

    @Override
    public void onDisable() {
        if (expansion != null) {
            expansion.unregister();
        }
        if (geo != null) {
            geo.shutdown();
        }
    }

    private void loadSettings() {
        Set<String> set = new HashSet<>();
        for (String s : getConfig().getStringList("supported")) {
            set.add(s.toLowerCase(Locale.ROOT));
        }
        supported = set;
    }

    public GeoService geo() {
        return geo;
    }

    /** Glyph id suffix for a country code: the lowercase code if we have a flag for it, else "unknown". */
    public String flagId(String code) {
        if (code != null) {
            String c = code.toLowerCase(Locale.ROOT);
            if (supported.contains(c)) {
                return c;
            }
        }
        return "unknown";
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        geo.resolve(event.getPlayer());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("countryflag.admin")) {
            sender.sendMessage(ChatColor.RED + "You don't have permission.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(PREFIX + "/" + label + " <reload | set <player> <CC> | reset <player> | info [player]>");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                reloadConfig();
                loadSettings();
                sender.sendMessage(PREFIX + "Config reloaded.");
            }
            case "set" -> {
                if (args.length < 3) {
                    sender.sendMessage(PREFIX + "/" + label + " set <player> <CC>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(PREFIX + "Player not online.");
                    return true;
                }
                String cc = args[2].toUpperCase(Locale.ROOT);
                if (!cc.matches("[A-Z]{2}")) {
                    sender.sendMessage(PREFIX + "Use a 2-letter country code, e.g. PH.");
                    return true;
                }
                geo.setManual(target.getUniqueId(), cc);
                sender.sendMessage(PREFIX + target.getName() + " is now " + cc + " (manual, never auto-refreshed).");
            }
            case "reset" -> {
                if (args.length < 2) {
                    sender.sendMessage(PREFIX + "/" + label + " reset <player>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(PREFIX + "Player not online.");
                    return true;
                }
                geo.clear(target.getUniqueId());
                geo.resolve(target);
                sender.sendMessage(PREFIX + "Re-detecting country for " + target.getName() + "...");
            }
            case "info" -> {
                Player target = null;
                if (args.length >= 2) {
                    target = Bukkit.getPlayerExact(args[1]);
                } else if (sender instanceof Player p) {
                    target = p;
                }
                if (target == null) {
                    sender.sendMessage(PREFIX + "Player not found.");
                    return true;
                }
                GeoService.Entry e = geo.getEntry(target.getUniqueId());
                if (e == null) {
                    sender.sendMessage(PREFIX + target.getName() + ": not detected yet.");
                } else {
                    sender.sendMessage(PREFIX + target.getName() + ": " + e.code()
                            + (e.manual() ? " (manual)" : "") + " -> flag_" + flagId(e.code()));
                }
            }
            default -> sender.sendMessage(PREFIX + "Unknown subcommand.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("countryflag.admin")) {
            return out;
        }
        if (args.length == 1) {
            for (String s : List.of("reload", "set", "reset", "info")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(p.getName());
                }
            }
        }
        return out;
    }
}
