package dm;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.*;

public final class MoneyScreen extends Screen {
    private static final String[] TABS = {"Flips", "Plan", "Hot", "Farms", "Tax", "Setup"};
    private static final int GOLD = 0xFFFFC83D, PANEL = 0xF0141419, SIDE = 0xFF1C1C24, CARD = 0xFF25252F;
    private final List<int[]> rects = new ArrayList<>(); // x, y, width, height, colour
    private int py, ph, top;
    private static int tab, page, minSales = 5;
    private static boolean byPercent;
    private int seen, left, panel;

    public MoneyScreen() { super(Component.literal("Donut Money")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (seen != Data.version) rebuildWidgets();
    }

    @Override
    protected void init() {
        seen = Data.version;
        rects.clear();
        int w = Math.min(width - 8, 440);
        ph = Math.min(height - 8, 250);
        int px = (width - w) / 2;
        py = (height - ph) / 2;
        rect(px, py, w, ph, PANEL);
        rect(px, py, w, 2, GOLD);
        rect(px, py + 2, 66, ph - 2, SIDE);
        text("§6§lDONUT MONEY", px + 74, py + 9, 150);
        for (int i = 0; i < TABS.length; i++) {
            int n = i, y = py + 8 + i * 24;
            if (tab == i) rect(px, y, 3, 20, GOLD);
            button((tab == i ? "§e§l" : "§7") + TABS[i], px + 6, y, 56, () -> { tab = n; page = 0; });
        }
        left = px + 74;
        panel = w - 82;
        top = py + 24;
        text("§8" + Data.status, left, py + ph - 12, panel);
        switch (tab) {
            case 0 -> flips();
            case 1 -> plan();
            case 2 -> hot();
            case 3 -> farms();
            case 4 -> tax();
            default -> setup();
        }
    }

    private void rect(int x, int y, int w, int h, int colour) {
        rects.add(new int[]{x, y, w, h, colour});
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        for (int[] r : rects) graphics.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], r[4]);
        super.extractRenderState(graphics); // buttons and text go on top
    }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> { action.run(); rebuildWidgets(); })
                .bounds(x, y, w, 20).build());
    }

    private void text(String s, int x, int y, int w) {
        addRenderableWidget(new StringWidget(x, y, w, 10, Component.literal(s), font));
    }

    /** A text box that remembers its value. */
    private void box(String setting, String hint, int x, int y, int w, int max) {
        text("§7" + hint, x, y, w);
        EditBox e = new EditBox(font, x, y + 11, w, 18, Component.literal(hint));
        e.setMaxLength(max);
        e.setValue(Data.get(setting, ""));
        e.setResponder(v -> { Data.SETTINGS.setProperty(setting, v); Data.save(); });
        addRenderableWidget(e);
    }

    private static long number(String setting) {
        try { return Market.parseMoney(Data.get(setting, "")); }
        catch (NumberFormatException e) { return 0; }
    }

    private record Card(String title, String detail, int accent, String copy) {}

    private void list(List<Card> cards, int y) {
        if (cards.isEmpty()) { text("§7Nothing yet. Set a budget and press Refresh.", left, y + 6, panel); return; }
        int bottom = py + ph - 36;
        int per = Math.max(1, (bottom - y) / 26);
        int pages = (cards.size() + per - 1) / per;
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = page * per; i < Math.min(cards.size(), (page + 1) * per); i++, y += 26) {
            Card c = cards.get(i);
            rect(left, y, panel, 24, CARD);
            rect(left, y, 2, 24, c.accent());
            text(c.title(), left + 7, y + 3, panel - 56);
            text(c.detail(), left + 7, y + 13, panel - 56);
            if (c.copy() != null)
                button("Copy", left + panel - 44, y + 2, 42, () -> {
                    minecraft.keyboardHandler.setClipboard(c.copy());
                    Data.status = "Copied sell price " + c.copy();
                    Data.version++;
                });
        }
        button("<", left, bottom + 2, 20, () -> page--);
        text((page + 1) + " / " + pages, left + 26, bottom + 8, 44);
        button(">", left + 74, bottom + 2, 20, () -> page++);
    }

    private void controls() {
        box("budget", "Budget", left, top, 76, 16);
        String[] presets = {"100k", "1m", "10m", "100m"};
        for (int i = 0; i < presets.length; i++) {
            String v = presets[i];
            button("§a" + v, left + 82 + i * 38, top + 10, 36, () -> {
                Data.SETTINGS.setProperty("budget", v);
                Data.save();
                page = 0;
            });
        }
        button("§eRefresh", left, top + 32, 70, Data::refresh);
        button("Min sales: " + minSales, left + 74, top + 32, 86, () -> minSales = minSales == 5 ? 10 : minSales == 10 ? 20 : 5);
        button(byPercent ? "Sort: %" : "Sort: $", left + 164, top + 32, 56, () -> byPercent = !byPercent);
        button("Apply", left + 224, top + 32, 44, () -> page = 0);
    }

    private static Card card(Market.Flip f) {
        return new Card("§f" + f.count() + "x " + f.name() + "  §a+" + Market.money(f.profit()) + " (" + (f.profit() * 100 / f.cost()) + "%)",
                "§7Buy §c" + Market.money(f.cost()) + " §7Sell §b" + Market.money(f.listAt()) + " §8" + f.sales() + " sales",
                0xFF55DD77, String.valueOf(f.listAt()));
    }

    private void flips() {
        controls();
        List<Card> cards = new ArrayList<>();
        for (var f : Market.flips(Data.sold, Data.listed, number("budget"), minSales, byPercent)) cards.add(card(f));
        list(cards, top + 56);
    }

    private void plan() {
        controls();
        long budget = number("budget"), cost = 0, profit = 0;
        List<Card> cards = new ArrayList<>();
        for (var f : Market.plan(Market.flips(Data.sold, Data.listed, budget, minSales, true), budget)) {
            cards.add(card(f));
            cost += f.cost();
            profit += f.profit();
        }
        text("Spend §c" + Market.money(cost) + "§r  Est. profit §a" + Market.money(profit), left, top + 56, panel);
        list(cards, top + 68);
    }

    private void hot() {
        button("§eRefresh", left, top, 70, Data::refresh);
        List<Card> cards = new ArrayList<>();
        int rank = 1;
        for (var h : Market.hot(Data.sold))
            cards.add(new Card("§6#" + rank++ + " §f" + h.name(),
                    "§a" + Market.money(h.money()) + " §7traded, " + h.sales() + " sales, ~" + Market.money(h.each()) + " each",
                    GOLD, null));
        list(cards, top + 24);
    }

    private void farms() {
        int w = (panel - 12) / 3;
        List<Map.Entry<String, Long>> ranked = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            int y = top + i * 31;
            box("farm" + i + "name", "Method " + (i + 1), left, y, w, 24);
            box("farm" + i + "price", "Price per item", left + w + 6, y, w, 16);
            box("farm" + i + "rate", "Items per hour", left + 2 * w + 12, y, w, 16);
            long hour = number("farm" + i + "price") * number("farm" + i + "rate");
            if (hour > 0) ranked.add(Map.entry(Data.get("farm" + i + "name", "Method " + (i + 1)), hour));
        }
        button("§eRank my methods", left, top + 126, 120, () -> { });
        ranked.sort(Map.Entry.<String, Long>comparingByValue().reversed());
        for (int i = 0; i < ranked.size(); i++)
            text((i + 1) + ". " + ranked.get(i).getKey() + " §a" + Market.money(ranked.get(i).getValue()) + "/h",
                    left + (i % 2) * (panel / 2), top + 152 + (i / 2) * 12, panel / 2 - 4);
    }

    private void tax() {
        box("tax", "Price (e.g. 850k)", left, top + 8, 120, 16);
        button("§eCalculate", left + 126, top + 18, 70, () -> { });
        long p = number("tax");
        rect(left, top + 50, panel, 34, CARD);
        text("§7Your listing: §f" + Market.money(p), left + 8, top + 56, panel - 16);
        text("§7Buyer pays about: §a" + Market.money(Math.round(p * (1 + Market.TAX))), left + 8, top + 69, panel - 16);
    }

    private void setup() {
        box("key", "API key (type /api in game, paste here)", left, top + 8, panel, 200);
        button("§eSave and load prices", left, top + 44, 140, Data::refresh);
        text("§cNever share your key.", left, top + 72, panel);
        text("§7This mod only reads prices.", left, top + 86, panel);
    }
}
