package dm;

import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Settings and price downloads. Only reads from the DonutSMP API. */
public final class Data {
    private static final String API = "https://api.donutsmp.net/v1/auction/";
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutmoney.properties");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    public static final Properties SETTINGS = new Properties();

    public static volatile List<Market.Entry> sold = List.of(), listed = List.of();
    public static volatile String status = "Press Refresh to load prices";
    public static volatile int version; // goes up when the screen should redraw
    private static volatile boolean busy;
    private static long lastRun;

    static {
        try (var r = Files.newBufferedReader(FILE)) { SETTINGS.load(r); } catch (Exception ignored) { }
    }

    public static String get(String k, String def) { return SETTINGS.getProperty(k, def); }

    public static void save() {
        try (var w = Files.newBufferedWriter(FILE)) { SETTINGS.store(w, "Donut Money. Contains your API key: do not share."); }
        catch (Exception e) { status = "Could not save settings"; }
    }

    public static void refresh() {
        String key = get("key", "").trim();
        if (key.isEmpty()) { status = "Add your API key in the Setup tab"; version++; return; }
        long now = System.currentTimeMillis();
        if (busy || now - lastRun < 20_000) { status = "Wait 20 seconds between refreshes"; version++; return; }
        busy = true;
        lastRun = now;
        status = "Loading prices...";
        version++;
        CompletableFuture.runAsync(() -> {
            try {
                sold = fetch("transactions", 10, key);
                listed = fetch("list", 15, key);
                status = "Loaded " + sold.size() + " sales, " + listed.size() + " listings at "
                        + java.time.LocalTime.now().withNano(0);
            } catch (Exception e) {
                status = "Failed: " + e.getMessage();
            } finally {
                busy = false;
                version++;
            }
        });
    }

    private static List<Market.Entry> fetch(String kind, int pages, String key) throws Exception {
        List<Market.Entry> all = new ArrayList<>();
        for (int page = 1; page <= pages; page++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API + kind + "/" + page))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + key);
            if (kind.equals("list")) b.method("GET", HttpRequest.BodyPublishers.ofString("{\"sort\":\"recently_listed\"}"));
            HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) {
                if (page > 1) break;
                throw new IllegalStateException("API error " + r.statusCode() + ". Check your key.");
            }
            all.addAll(Market.parse(r.body()));
        }
        if (all.isEmpty()) throw new IllegalStateException("no readable " + kind + " data");
        return all;
    }
}
