package dm;

import com.google.gson.*;
import java.util.*;

/** Price maths. No Minecraft code in here. */
public final class Market {
    public static final double TAX = 0.02;
    static final int MIN_SALES = 5;

    public record Entry(String key, String name, int count, long price) {}
    public record Flip(String name, int count, long cost, long listAt, long profit, int sales) {}
    public record Hot(String name, long money, int sales, long each) {}

    /** "500k", "5m", "1.2b" or "250000" */
    public static long parseMoney(String s) {
        s = s.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("$", "");
        if (s.isEmpty()) throw new NumberFormatException();
        double mult = switch (s.charAt(s.length() - 1)) {
            case 'k' -> 1e3; case 'm' -> 1e6; case 'b' -> 1e9; default -> 1;
        };
        if (mult != 1) s = s.substring(0, s.length() - 1);
        double v = Double.parseDouble(s) * mult;
        if (!(v > 0 && v < 1e15)) throw new NumberFormatException();
        return Math.round(v);
    }

    public static String money(long v) {
        if (v >= 1_000_000_000L) return String.format(Locale.ROOT, "$%.2fB", v / 1e9);
        if (v >= 1_000_000L) return String.format(Locale.ROOT, "$%.2fM", v / 1e6);
        if (v >= 1_000L) return String.format(Locale.ROOT, "$%.1fK", v / 1e3);
        return "$" + v;
    }

    public static List<Entry> parse(String json) {
        List<Entry> out = new ArrayList<>();
        JsonElement result = JsonParser.parseString(json).getAsJsonObject().get("result");
        if (result == null || !result.isJsonArray()) return out;
        for (JsonElement el : result.getAsJsonArray()) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            if (!o.has("item") || !o.get("item").isJsonObject() || !o.has("price")) continue;
            JsonObject item = o.getAsJsonObject("item");
            String id = text(item, "id");
            int count = item.has("count") ? item.get("count").getAsInt() : 1;
            long price = o.get("price").getAsLong();
            if (id.isEmpty() || count < 1 || price <= 0) continue;
            String shown = text(item, "display_name");
            String name = id.replace("minecraft:", "").replace('_', ' ');
            // Enchants, contents and custom names change the value, so they are part of the key.
            String key = id + "|" + shown + "|" + item.get("enchants") + "|" + item.get("contents") + "|" + item.get("lore");
            if (!shown.isEmpty()) name = shown + " (" + name + ")";
            JsonElement ench = item.get("enchants");
            if (ench != null && !ench.isJsonNull() && ench.toString().contains("minecraft:")) name += " [enchanted]";
            out.add(new Entry(key, name, count, price));
        }
        return out;
    }

    private static String text(JsonObject o, String f) {
        JsonElement e = o.get(f);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static Map<String, List<Entry>> group(List<Entry> list) {
        Map<String, List<Entry>> m = new HashMap<>();
        for (Entry e : list) m.computeIfAbsent(e.key(), k -> new ArrayList<>()).add(e);
        return m;
    }

    private static double median(List<Entry> sales) {
        double[] p = sales.stream().mapToDouble(e -> (double) e.price() / e.count()).sorted().toArray();
        int n = p.length;
        return n % 2 == 1 ? p[n / 2] : (p[n / 2 - 1] + p[n / 2]) / 2;
    }

    /** Cheap listings that recently sold for more. Tax is counted on both sides to stay cautious. */
    public static List<Flip> flips(List<Entry> sold, List<Entry> listed, long budget, int minSales, boolean byPercent) {
        Map<String, List<Entry>> history = group(sold);
        List<Flip> out = new ArrayList<>();
        for (Entry l : listed) {
            List<Entry> h = history.get(l.key());
            if (h == null || h.size() < minSales) continue;
            long cost = (long) Math.ceil(l.price() * (1 + TAX));
            long listAt = (long) Math.floor(median(h) * l.count() / (1 + TAX));
            long profit = listAt - cost;
            if (cost > budget || profit < cost * 0.10) continue;
            out.add(new Flip(l.name(), l.count(), cost, listAt, profit, h.size()));
        }
        Comparator<Flip> c = byPercent
                ? Comparator.comparingDouble((Flip f) -> (double) f.profit() / f.cost())
                : Comparator.comparingLong(Flip::profit);
        out.sort(c.reversed());
        return out.stream().distinct().limit(60).toList();
    }

    /** Spreads a budget: best percentage first, max 2 of one item, max 40% of budget on one buy. */
    public static List<Flip> plan(List<Flip> flips, long budget) {
        List<Flip> sorted = new ArrayList<>(flips);
        sorted.sort(Comparator.comparingDouble((Flip f) -> (double) f.profit() / f.cost()).reversed());
        List<Flip> out = new ArrayList<>();
        Map<String, Integer> used = new HashMap<>();
        long left = budget;
        for (Flip f : sorted) {
            if (f.cost() > left || f.cost() > budget * 0.4 || used.getOrDefault(f.name(), 0) >= 2) continue;
            out.add(f);
            used.merge(f.name(), 1, Integer::sum);
            left -= f.cost();
        }
        return out;
    }

    /** Items that moved the most money recently: the things worth farming or gathering. */
    public static List<Hot> hot(List<Entry> sold) {
        List<Hot> out = new ArrayList<>();
        for (List<Entry> h : group(sold).values()) {
            if (h.size() < MIN_SALES) continue;
            long total = h.stream().mapToLong(Entry::price).sum();
            out.add(new Hot(h.get(0).name(), total, h.size(), Math.round(median(h))));
        }
        out.sort(Comparator.comparingLong(Hot::money).reversed());
        return out.subList(0, Math.min(40, out.size()));
    }
}
