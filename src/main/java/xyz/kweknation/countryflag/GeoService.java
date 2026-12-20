package xyz.kweknation.countryflag;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks up and remembers each player's country. Only UUID -> country code is stored on disk
 * (never IP addresses). Lookups run on a single background thread, throttled to stay under
 * the free ip-api.com limit of 45 requests/minute.
 */
public final class GeoService {

    public record Entry(String code, long time, boolean manual) {}

    private static final String DEFAULT_URL = "http://ip-api.com/json/%ip%?fields=status,countryCode";
    private static final Pattern CODE = Pattern.compile("\"countryCode\"\\s*:\\s*\"([A-Za-z]{2})\"");
    private static final long MIN_GAP_MS = 1500L;

    private final CountryFlagPlugin plugin;
    private final File dataFile;
    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private long nextSlot = 0L;

    GeoService(CountryFlagPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "CountryFlag-Geo");
            t.setDaemon(true);
            return t;
        });
    }

    void load() {
        if (!dataFile.exists()) {
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) {
            return;
        }
        for (String key : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                String code = sec.getString(key + ".code");
                if (code == null || !code.matches("[A-Z]{2}")) {
                    continue;
                }
                entries.put(id, new Entry(code, sec.getLong(key + ".time"), sec.getBoolean(key + ".manual")));
            } catch (IllegalArgumentException ignored) {
                // bad uuid key, skip
            }
        }
    }

    void shutdown() {
        saveNow();
        scheduler.shutdownNow();
    }

    public String get(UUID id) {
        Entry e = entries.get(id);
        return e == null ? null : e.code();
    }

    public Entry getEntry(UUID id) {
        return entries.get(id);
    }

    public void setManual(UUID id, String code) {
        entries.put(id, new Entry(code.toUpperCase(Locale.ROOT), System.currentTimeMillis(), true));
        scheduler.execute(this::saveNow);
    }

    public void clear(UUID id) {
        entries.remove(id);
        scheduler.execute(this::saveNow);
    }

    /** Call on the main thread (needs the player's address). Does nothing if we already know the country. */
    public void resolve(Player player) {
        UUID id = player.getUniqueId();
        long maxAge = Math.max(1, plugin.getConfig().getInt("refresh-days", 30)) * 86_400_000L;
        Entry e = entries.get(id);
        if (e != null && (e.manual() || System.currentTimeMillis() - e.time() < maxAge)) {
            return;
        }
        InetSocketAddress sock = player.getAddress();
        InetAddress addr = sock == null ? null : sock.getAddress();
        if (addr == null) {
            return;
        }
        if (isLocal(addr)) {
            String fb = plugin.getConfig().getString("local-fallback", "");
            if (fb != null && fb.matches("[A-Za-z]{2}")) {
                // time = 0 -> treated as expired, so a real IP is looked up next time
                entries.put(id, new Entry(fb.toUpperCase(Locale.ROOT), 0L, false));
            }
            return;
        }
        String ip = addr.getHostAddress();
        scheduler.schedule(() -> lookup(id, ip, 0), reserveDelay(), TimeUnit.MILLISECONDS);
    }

    private synchronized long reserveDelay() {
        long now = System.currentTimeMillis();
        long at = Math.max(now, nextSlot);
        nextSlot = at + MIN_GAP_MS;
        return at - now;
    }

    private void lookup(UUID id, String ip, int attempt) {
        try {
            String url = plugin.getConfig().getString("api-url", DEFAULT_URL).replace("%ip%", ip);
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "CountryFlag-Plugin")
                    .GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 429) {
                if (attempt < 2) {
                    scheduler.schedule(() -> lookup(id, ip, attempt + 1), 65, TimeUnit.SECONDS);
                } else {
                    plugin.getLogger().warning("Geo API rate limit hit; gave up for one player.");
                }
                return;
            }
            if (res.statusCode() != 200) {
                plugin.getLogger().warning("Geo API returned HTTP " + res.statusCode());
                return;
            }
            String body = res.body();
            Matcher m = CODE.matcher(body);
            if (!body.contains("\"success\"") || !m.find()) {
                return;
            }
            entries.put(id, new Entry(m.group(1).toUpperCase(Locale.ROOT), System.currentTimeMillis(), false));
            saveNow();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            plugin.getLogger().warning("Geo lookup failed: " + ex.getMessage());
        }
    }

    private synchronized void saveNow() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Entry> en : entries.entrySet()) {
            String k = "players." + en.getKey();
            y.set(k + ".code", en.getValue().code());
            y.set(k + ".time", en.getValue().time());
            y.set(k + ".manual", en.getValue().manual());
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save data.yml: " + ex.getMessage());
        }
    }

    static boolean isLocal(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (b.length == 16 && (b[0] & 0xFE) == 0xFC) {
            return true; // IPv6 unique-local
        }
        return b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64; // CGNAT 100.64.0.0/10
    }
}
