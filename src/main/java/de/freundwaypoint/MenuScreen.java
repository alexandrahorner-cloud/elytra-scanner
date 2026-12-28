package de.freundwaypoint;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Menü auf ß im Stil der Apple-Systemeinstellungen: links die Freunde, rechts ihre Einstellungen. */
public class MenuScreen extends Screen {
    /** Zusätzliche Seite in der Seitenleiste, zum Beispiel vom Queue Bot. */
    public interface Page {
        String id();

        String title();

        int color();

        void render(MenuScreen ui, DrawContext c, double x, double y0, double inner, double h);

        default void scroll(double amount) { }

        default void closed() { }
    }

    public static final List<Page> PAGES = new ArrayList<>();
    private static final int MAX_NAMES = 60;

    private static final int KEY_BACKSPACE = 259;
    private static final int SETTINGS = -1;
    public static final int CARD = 0x1AFFFFFF;
    public static final double ROW = 22;
    private static final double SIDE = 132, ITEM = 20;
    private static final int COLUMNS = 12, GRID_ROWS = 10;
    private static final int FIELD = 0x26FFFFFF;

    /** Klickbare Fläche; drag bekommt die Mausposition von 0 bis 1. */
    private record Area(String id, double x, double y, double w, double h, Runnable click, Drag drag) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public interface Drag {
        void to(double x, double y);
    }

    private final Config config = FreundWaypoint.config;
    private final long opened = System.nanoTime();
    private final Map<String, Double> motion = new HashMap<>();
    private List<Area> areas = new ArrayList<>();
    private Area dragging;
    private int selected = FreundWaypoint.config.friends.isEmpty() ? SETTINGS : 0;
    private String picker = "";     // "", "waypoint" oder "glow"
    private boolean spectrum;
    private String view;            // "settings", "friends", "friend" oder die id einer Page
    private String focus = "";      // Textfeld, in das gerade getippt wird
    private Typing typing;
    private String typedName = "";
    private double scroll;
    private long copiedUntil;
    private long lastFrame = System.nanoTime();
    private double step;
    private double x0, y0, w, h, mx, my;

    private record Typing(String value, String allowed, int max, Consumer<String> set, Runnable enter) { }

    MenuScreen() {
        this(FreundWaypoint.config.friends.isEmpty() ? "settings" : PAGES.isEmpty() ? "friend" : "friends");
        if (config.friends.isEmpty() && PAGES.isEmpty()) focus = "name";
        if (FreundWaypoint.request != null && !PAGES.isEmpty()) view = "friends";
    }

    protected MenuScreen(String view) {
        super(Text.literal("Menü"));
        this.view = view;
    }

    /** Mitte einer Fläche, für automatische Tests. */
    public double[] center(String id) {
        for (Area a : areas) if (a.id.equals(id)) return new double[]{a.x + a.w / 2, a.y + a.h / 2};
        return null;
    }

    // ---------------------------------------------------------------- Zeichnen

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        step = Math.min(1.0, (now - lastFrame) / 1e9 * 14);
        lastFrame = now;
        mx = mouseX;
        my = mouseY;
        areas = new ArrayList<>();
        typing = null;
        if (selected >= config.friends.size()) selected = config.friends.size() - 1;
        if (view.equals("friend") && selected < 0) view = PAGES.isEmpty() ? "settings" : "friends";

        w = Math.min(410, width - 12);
        h = Math.min(228, height - 10);
        x0 = Math.floor((width - w) / 2);
        y0 = Math.floor((height - h) / 2);
        double open = 1 - Math.pow(1 - Math.min(1, (now - opened) / 2.2e8), 3);
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(0, (float) ((1 - open) * 16));

        Ui.shadow(c, x0, y0, w, h, 13);
        Ui.round(c, x0 - 0.5, y0 - 0.5, w + 1, h + 1, 13.5, 0x40FFFFFF);
        Ui.round(c, x0, y0, w, h, 13, 0xFF1C1C1F);
        Ui.round(c, x0 + 6, y0 + 6, SIDE, h - 12, 9, 0xFF2A2A2E);
        if (PAGES.isEmpty()) sidebar(c);
        else navigation(c);

        double x = x0 + SIDE + 18, inner = w - SIDE - 30;
        Page extra = page();
        if (extra != null) extra.render(this, c, x, y0, inner, h);
        else if (view.equals("friend") && !picker.isEmpty()) colorPage(c, x, inner);
        else if (view.equals("friend")) friendPage(c, x, inner);
        else if (view.equals("friends")) friendsPage(c, x, inner);
        else settingsPage(c, x, inner);
        c.getMatrices().popMatrix();
    }

    private Page page() {
        for (Page p : PAGES) if (p.id().equals(view)) return p;
        return null;
    }

    /** Seitenleiste mit bunten Symbolen, wenn es mehr als nur Freunde gibt. */
    private void navigation(DrawContext c) {
        double x = x0 + 12, inner = SIDE - 12, y = y0 + 34;
        Ui.text(c, "Queue Bot", x + 3, y0 + 20, Ui.Face.TITLE, Ui.TEXT);
        for (Page p : PAGES) {
            entry(c, p.id(), p.title(), p.color(), x, y, inner, view.equals(p.id()));
            y += 23;
        }
        y += 6;
        Ui.line(c, x + 4, y - 3, inner - 8);
        y += 3;
        entry(c, "friends", "Freunde", 0xFF30D158, x, y, inner, view.startsWith("friend"));
        if (FreundWaypoint.request != null) Ui.dot(c, x + inner - 10, y + 10.5, 3.5, Ui.RED);
        entry(c, "settings", "Waypoints", 0xFF8E8E93, x, y + 23, inner, view.equals("settings"));
    }

    private void entry(DrawContext c, String id, String title, int color, double x, double y, double iw, boolean active) {
        if (active) Ui.round(c, x, y, iw, 21, 6, Ui.BLUE);
        else if (hover(x, y, iw, 21)) Ui.round(c, x, y, iw, 21, 6, 0x18FFFFFF);
        double ix = x + 5, iy = y + 3.5, cx = ix + 7, cy = iy + 7;
        Ui.round(c, ix, iy, 14, 14, 3.5, color);
        switch (id) {
            case "bot" -> Ui.play(c, ix + 5, cy, 6, 7, Ui.TEXT);
            case "items" -> {
                for (int i = 0; i < 4; i++) Ui.round(c, ix + 3 + i % 2 * 4.5, iy + 3 + i / 2 * 4.5, 3.5, 3.5, 1, Ui.TEXT);
            }
            case "discord" -> {
                Ui.round(c, ix + 2.5, iy + 3, 9, 6.5, 2.5, Ui.TEXT);
                Ui.tip(c, ix + 5.5, iy + 9, 3, 2.5, Ui.TEXT);
            }
            case "view" -> {
                Ui.round(c, ix + 2, iy + 4, 10, 6, 3, Ui.TEXT);
                Ui.dot(c, cx, cy, 2, color);
            }
            case "friends" -> {
                Ui.dot(c, cx, iy + 4.8, 2.3, Ui.TEXT);
                Ui.round(c, ix + 3, iy + 8, 8, 4, 2, Ui.TEXT);
            }
            default -> {
                Ui.dot(c, cx, iy + 6, 3.6, Ui.TEXT);
                Ui.tip(c, cx, iy + 8.5, 4.5, 4, Ui.TEXT);
                Ui.dot(c, cx, iy + 6, 1.4, color);
            }
        }
        Ui.text(c, title, x + 25, y + 10.5, Ui.Face.BODY, Ui.TEXT);
        area("nav-" + id, x, y, iw, 21, () -> open(id));
    }

    private void addRow(DrawContext c, double x, double y, double fw) {
        field(c, "name", x, y, fw - 22, typedName, "Name eintragen", "[\\w., ]", MAX_NAMES, v -> typedName = v, this::addTypedName);
        double px = x + fw - 9, py = y + 9;
        Ui.dot(c, px, py, 8.5, typedName.isBlank() ? 0x33FFFFFF : Ui.BLUE);
        Ui.rect(c, px - 4, py - 0.75, 8, 1.5, Ui.TEXT);
        Ui.rect(c, px - 0.75, py - 4, 1.5, 8, Ui.TEXT);
        area("add", px - 10, py - 10, 20, 20, this::addTypedName);
    }

    private void friendsPage(DrawContext c, double x, double inner) {
        header(c, x, inner, "Freunde");
        addRow(c, x, y0 + 38, inner);
        double bottom = y0 + h - 12;
        String request = FreundWaypoint.request;
        if (request != null) {
            bottom -= 22;
            button(c, "accept", x, bottom, inner, 22, request + " annehmen", Ui.GREEN, 0xFF06330F, () -> {
                FreundWaypoint.accept();
                show(config.friends.size() - 1);
            });
            bottom -= 6;
        }
        double top = y0 + 64, space = bottom - top;
        if (config.friends.isEmpty()) {
            Ui.text(c, "Noch niemand eingetragen.", x + 3, top + 8, Ui.Face.SMALL, Ui.GRAY);
            return;
        }
        double all = config.friends.size() * ROW;
        scroll = Math.clamp(scroll, 0.0, Math.max(0.0, all - space));
        Ui.round(c, x, top, inner, Math.min(all, space), 8, CARD);
        c.enableScissor((int) x, (int) Math.ceil(top), (int) Math.ceil(x + inner), (int) (top + space));
        for (int i = 0; i < config.friends.size(); i++) {
            double y = top + i * ROW - scroll;
            if (y + ROW <= top || y >= top + space) continue;
            String name = config.friends.get(i);
            int index = i;
            if (hover(x, y, inner, ROW)) Ui.round(c, x, y, inner, ROW, 8, 0x14FFFFFF);
            Ui.dot(c, x + 14, y + ROW / 2, 5, 0x55FFFFFF);
            Ui.dot(c, x + 14, y + ROW / 2, 4.4, 0xFF000000 | config.style(name).waypointColor);
            Ui.text(c, name, x + 25, y + ROW / 2, Ui.Face.BODY, Ui.TEXT);
            Ui.text(c, "\u203A", x + inner - 14, y + ROW / 2 - 1, Ui.Face.TITLE, Ui.GRAY);
            if (i > 0) Ui.line(c, x + 25, y, inner - 25);
            area("friend" + i, x, y, inner, ROW, () -> show(index));
        }
        c.disableScissor();
    }

    private void sidebar(DrawContext c) {
        double x = x0 + 12, inner = SIDE - 12;
        Ui.text(c, "Freunde", x + 3, y0 + 20, Ui.Face.TITLE, Ui.TEXT);

        addRow(c, x, y0 + 32, inner);

        double bottom = y0 + h - 12 - ITEM;
        item(c, "settings", x, bottom, inner, "Einstellungen", 0, view.equals("settings"), () -> open("settings"));
        String request = FreundWaypoint.request;
        if (request != null) {
            bottom -= 24;
            Ui.round(c, x, bottom, inner, 20, 6, hover(x, bottom, inner, 20) ? 0xFF3BE068 : Ui.GREEN);
            Ui.centered(c, fit(request + " annehmen", inner - 8, Ui.Face.BOLD), x + inner / 2, bottom + 10, Ui.Face.BOLD, 0xFF06330F);
            area("accept", x, bottom, inner, 20, () -> {
                FreundWaypoint.accept();
                show(config.friends.size() - 1);
            });
        }

        double top = y0 + 56, space = bottom - 5 - top;
        scroll = Math.clamp(scroll, 0.0, Math.max(0.0, config.friends.size() * ITEM - space));
        if (config.friends.isEmpty()) {
            Ui.text(c, "Noch niemand da", x + 3, top + 10, Ui.Face.SMALL, Ui.GRAY);
        }
        c.enableScissor((int) x, (int) top, (int) (x + inner), (int) (top + space));
        for (int i = 0; i < config.friends.size(); i++) {
            double y = top + i * ITEM - scroll;
            if (y + ITEM <= top || y >= top + space) continue;
            String name = config.friends.get(i);
            int index = i;
            item(c, "friend" + i, x, y, inner, name, 0xFF000000 | config.style(name).waypointColor, view.equals("friend") && selected == i, () -> show(index));
        }
        c.disableScissor();
    }

    private void item(DrawContext c, String id, double x, double y, double iw, String text, int dot, boolean active, Runnable click) {
        if (active) Ui.round(c, x, y, iw, ITEM - 1, 6, Ui.BLUE);
        else if (hover(x, y, iw, ITEM - 1)) Ui.round(c, x, y, iw, ITEM - 1, 6, 0x18FFFFFF);
        double tx = x + 7;
        if (dot != 0) {
            Ui.dot(c, x + 11, y + 9.5, 4.5, 0x55FFFFFF);
            Ui.dot(c, x + 11, y + 9.5, 4, dot);
            tx = x + 20;
        }
        Ui.text(c, fit(text, x + iw - 5 - tx, Ui.Face.BODY), tx, y + 9.5, Ui.Face.BODY, Ui.TEXT);
        area(id, x, y, iw, ITEM - 1, click);
    }

    public void header(DrawContext c, double x, double inner, String title) {
        Ui.text(c, fit(title, inner - 50, Ui.Face.TITLE), x, y0 + 20, Ui.Face.TITLE, Ui.TEXT);
        double bw = 42;
        Ui.round(c, x + inner - bw, y0 + 11, bw, 18, 9, hover(x + inner - bw, y0 + 11, bw, 18) ? 0xFF409CFF : Ui.BLUE);
        Ui.centered(c, "Fertig", x + inner - bw / 2, y0 + 20, Ui.Face.BOLD, Ui.TEXT);
        area("done", x + inner - bw, y0 + 11, bw, 18, this::close);
    }

    private void friendPage(DrawContext c, double x, double inner) {
        String name = config.friends.get(selected);
        Config.Style style = config.style(name);
        if (PAGES.isEmpty()) {
            header(c, x, inner, name);
        } else {
            header(c, x, inner, "\u2039  " + name);
            area("friends-back", x, y0 + 10, inner - 50, 20, () -> open("friends"));
        }
        var seen = FreundWaypoint.SEEN.get(name);
        String state = "Gerade nicht zu sehen";
        if (seen != null && client.player != null && seen.waypoint().world().equals(FreundWaypoint.world(client))) {
            state = Math.round(Math.sqrt(client.player.squaredDistanceTo(seen.position()))) + " m entfernt";
        } else if (seen != null) {
            state = "In einer anderen Welt";
        }
        Ui.text(c, state, x, y0 + 36, Ui.Face.SMALL, Ui.GRAY);

        double y = y0 + 46;
        Ui.round(c, x, y, inner, ROW * 2, 8, CARD);
        toggle(c, "waypoint", x, y, inner, "Waypoint", style.waypoint, () -> style.waypoint = !style.waypoint);
        Ui.line(c, x + 10, y + ROW, inner - 10);
        colorRow(c, "waypoint", x, y + ROW, inner, "Farbe vom Waypoint", style.waypointColor);

        y += ROW * 2 + 9;
        Ui.round(c, x, y, inner, ROW * 2, 8, CARD);
        toggle(c, "glow", x, y, inner, "Leuchten", style.glow, () -> style.glow = !style.glow);
        Ui.line(c, x + 10, y + ROW, inner - 10);
        colorRow(c, "glow", x, y + ROW, inner, "Farbe vom Leuchten", style.glowColor);

        y += ROW * 2 + 9;
        Ui.round(c, x, y, inner, ROW, 8, hover(x, y, inner, ROW) ? 0x28FFFFFF : CARD);
        Ui.centered(c, "Entfernen", x + inner / 2, y + ROW / 2, Ui.Face.BODY, Ui.RED);
        area("remove", x, y, inner, ROW, () -> {
            config.removeFriend(name);
            FreundWaypoint.SEEN.remove(name);
        });
    }

    private void settingsPage(DrawContext c, double x, double inner) {
        header(c, x, inner, PAGES.isEmpty() ? "Einstellungen" : "Waypoints");
        double y = y0 + 40;
        Ui.round(c, x, y, inner, ROW * 2, 8, CARD);
        Ui.text(c, "Dein Name", x + 10, y + ROW / 2, Ui.Face.BODY, Ui.TEXT);
        Ui.right(c, client.getSession().getUsername(), x + inner - 10, y + ROW / 2, Ui.Face.BODY, Ui.GRAY);
        Ui.line(c, x + 10, y + ROW, inner - 10);
        toggle(c, "share", x, y + ROW, inner, "Mich meinen Freunden zeigen", config.sharing, () -> {
            if (!config.sharing && config.cleanCode().isEmpty()) focus = "code";
            else FreundWaypoint.toggle(client);
        });

        y += ROW * 2 + 8;
        Ui.round(c, x, y, inner, ROW, 8, CARD);
        slider(c, "size", x, y, inner, "Waypoint-Größe", config.size + " %",
                (config.size - Config.MIN_SIZE) / (double) (Config.MAX_SIZE - Config.MIN_SIZE),
                v -> config.size = Config.MIN_SIZE + (int) Math.round(v * (Config.MAX_SIZE - Config.MIN_SIZE) / 10) * 10);

        y += ROW + 8;
        Ui.round(c, x, y, inner, ROW * 2 + 2, 8, CARD);
        Ui.text(c, "Freundes-Code", x + 10, y + ROW / 2 + 1, Ui.Face.BODY, Ui.TEXT);
        field(c, "code", x + 100, y + 3, inner - 103, config.code, "Code eintragen", "[A-Za-z0-9 -]", 40, v -> config.code = v, () -> focus = "");
        double by = y + ROW + 2;
        boolean copy = !config.cleanCode().isEmpty();
        Ui.line(c, x + 10, by, inner - 10);
        Ui.centered(c, System.currentTimeMillis() < copiedUntil ? "Kopiert" : copy ? "Code kopieren" : "Neuen Code erstellen",
                x + inner / 2, by + ROW / 2, Ui.Face.BODY, Ui.BLUE);
        area("code", x, by, inner, ROW, () -> {
            if (!copy) config.code = Config.newCode();
            client.keyboard.setClipboard(config.code);
            copiedUntil = System.currentTimeMillis() + 1500;
        });

        boolean online = FreundWaypoint.connected();
        double ty = y + ROW * 2 + 11;
        Ui.dot(c, x + 13, ty, 2.5, online ? Ui.GREEN : 0xFF77777C);
        Ui.text(c, online ? "Verbunden" : copy ? "Verbindet nach dem Schließen" : "Alle Freunde brauchen denselben Code.",
                x + 20, ty, Ui.Face.SMALL, Ui.GRAY);
    }

    private void colorPage(DrawContext c, double x, double inner) {
        Config.Style style = config.style(config.friends.get(selected));
        boolean waypoint = picker.equals("waypoint");
        int current = waypoint ? style.waypointColor : style.glowColor;
        header(c, x, inner, waypoint ? "Waypoint-Farbe" : "Leucht-Farbe");

        // Umschalter Raster / Spektrum
        double y = y0 + 36;
        segments(c, "tab", x, y, inner, new String[]{"Raster", "Spektrum"}, spectrum ? 1 : 0, i -> spectrum = i == 1);

        y += 23;
        double ph = y0 + h - 40 - y;
        if (spectrum) {
            Ui.image(c, "spectrum", x, y, inner, ph, (u, v) -> spectrumColor(u, v));
            areas.add(new Area("colors", x, y, inner, ph, null, (u, v) -> pick(style, waypoint, spectrumColor(u, v))));
            if (dragging != null && dragging.id.equals("colors")) {
                double cx = Math.clamp(mx, x, x + inner), cy = Math.clamp(my, y, y + ph);
                Ui.dot(c, cx, cy, 7, 0x60000000);
                Ui.dot(c, cx, cy, 6.5, Ui.TEXT);
                Ui.dot(c, cx, cy, 5, 0xFF000000 | current);
            }
        } else {
            double cw = inner / COLUMNS, ch = ph / GRID_ROWS;
            int found = -1;
            for (int i = 0; i < COLUMNS * GRID_ROWS; i++) {
                int rgb = gridColor(i % COLUMNS, i / COLUMNS);
                Ui.rect(c, x + i % COLUMNS * cw, y + i / COLUMNS * ch, cw, ch, 0xFF000000 | rgb);
                if (rgb == current && found < 0) found = i;
            }
            if (found >= 0) {
                double sx = x + found % COLUMNS * cw, sy = y + found / COLUMNS * ch;
                Ui.round(c, sx - 2.5, sy - 2.5, cw + 5, ch + 5, 4, 0x70000000);
                Ui.round(c, sx - 2, sy - 2, cw + 4, ch + 4, 3.5, Ui.TEXT);
                Ui.round(c, sx, sy, cw, ch, 2, 0xFF000000 | current);
            }
            areas.add(new Area("colors", x, y, inner, ph, null, (u, v) -> pick(style, waypoint,
                    gridColor((int) Math.min(COLUMNS - 1, u * COLUMNS), (int) Math.min(GRID_ROWS - 1, v * GRID_ROWS)))));
        }

        double by = y0 + h - 22;
        Ui.dot(c, x + 10, by, 10, 0x55FFFFFF);
        Ui.dot(c, x + 10, by, 9, 0xFF000000 | current);
        Ui.text(c, String.format("#%06X", current), x + 27, by, Ui.Face.BODY, Ui.GRAY);
        double bw = 60;
        Ui.round(c, x + inner - bw, by - 9, bw, 18, 9, hover(x + inner - bw, by - 9, bw, 18) ? 0x40FFFFFF : 0x28FFFFFF);
        Ui.centered(c, "\u2039  Zurück", x + inner - bw / 2, by, Ui.Face.BOLD, Ui.TEXT);
        area("back", x + inner - bw, by - 9, bw, 18, () -> picker = "");
    }

    /** Erste Zeile Weiß bis Schwarz, darunter zwölf Farbtöne von dunkel nach hell. */
    static int gridColor(int column, int row) {
        if (row == 0) return Ui.hsl(0, 0, 1 - column / (COLUMNS - 1.0));
        return Ui.hsl(195 + column * 30, 0.95, 0.12 + (row - 1) * 0.0975);
    }

    /** Waagerecht der Farbton, senkrecht von Weiß über die volle Farbe bis Schwarz. */
    private static int spectrumColor(double u, double v) {
        return Ui.hsl(Math.min(u, 0.9999) * 360, 1, 1 - v);
    }

    private static void pick(Config.Style style, boolean waypoint, int rgb) {
        if (waypoint) style.waypointColor = rgb;
        else style.glowColor = rgb;
    }

    // ---------------------------------------------------------------- Bausteine

    public void toggle(DrawContext c, String id, double x, double y, double rw, String label, boolean on, Runnable click) {
        Ui.text(c, label, x + 10, y + ROW / 2, Ui.Face.BODY, Ui.TEXT);
        double t = move("toggle" + id + selected, on ? 1 : 0), sx = x + rw - 37, cy = y + ROW / 2;
        Ui.round(c, sx, cy - 8, 27, 16, 8, 0xFF48484C);
        if (t > 0.01) Ui.round(c, sx, cy - 8, 27, 16, 8, (int) (255 * t) << 24 | Ui.GREEN & 0xFFFFFF);
        Ui.dot(c, sx + 8 + t * 11, cy + 0.5, 6.8, 0x30000000);
        Ui.dot(c, sx + 8 + t * 11, cy, 6.5, Ui.TEXT);
        area("toggle-" + id, x, y, rw, ROW, click);
    }

    private void colorRow(DrawContext c, String id, double x, double y, double rw, String label, int rgb) {
        double cy = y + ROW / 2;
        Ui.text(c, label, x + 10, cy, Ui.Face.BODY, Ui.TEXT);
        boolean over = hover(x, y, rw, ROW);
        Ui.dot(c, x + rw - 27, cy, 7.5, over ? 0xAAFFFFFF : 0x55FFFFFF);
        Ui.dot(c, x + rw - 27, cy, 6.5, 0xFF000000 | rgb);
        Ui.text(c, "\u203A", x + rw - 14, cy - 1, Ui.Face.TITLE, Ui.GRAY);
        area("color-" + id, x, y, rw, ROW, () -> picker = id);
    }

    public interface Value {
        void set(double v);
    }

    public void slider(DrawContext c, String id, double x, double y, double rw, String label, String value, double at, Value set) {
        double cy = y + ROW / 2, sx = x + 88, sw = rw - 88 - 42;
        Ui.text(c, label, x + 10, cy, Ui.Face.BODY, Ui.TEXT);
        Ui.right(c, value, x + rw - 10, cy, Ui.Face.SMALL, Ui.GRAY);
        Ui.round(c, sx, cy - 1.5, sw, 3, 1.5, 0x44FFFFFF);
        double kx = sx + 6 + at * (sw - 12);
        Ui.round(c, sx, cy - 1.5, kx - sx, 3, 1.5, Ui.BLUE);
        Ui.dot(c, kx, cy + 0.7, 6.4, 0x40000000);
        Ui.dot(c, kx, cy, 6, Ui.TEXT);
        areas.add(new Area(id, sx + 6, y, sw - 12, ROW, null, (u, v) -> set.set(u)));
        areas.add(new Area(id + "-rand", sx - 2, y, sw + 4, ROW, null, (u, v) -> set.set(Math.clamp((u * (sw + 4) - 8) / (sw - 12), 0.0, 1.0))));
    }

    /** Umschalter mit mehreren Möglichkeiten nebeneinander. */
    public void segments(DrawContext c, String id, double x, double y, double sw, String[] labels, int index, IntConsumer pick) {
        double part = sw / labels.length;
        Ui.round(c, x, y, sw, 17, 6, 0x22FFFFFF);
        Ui.round(c, x + 1.5 + move("seg" + id, index) * part, y + 1.5, part - 3, 14, 5, 0xFF636368);
        for (int i = 0; i < labels.length; i++) {
            int n = i;
            Ui.centered(c, labels[i], x + part * (i + 0.5), y + 8.5, Ui.Face.BOLD, Ui.TEXT);
            area(id + i, x + part * i, y, part, 17, () -> pick.accept(n));
        }
    }

    public void button(DrawContext c, String id, double x, double y, double bw, double bh, String label, int color, int text, Runnable click) {
        Ui.round(c, x, y, bw, bh, Math.min(8, bh / 2), color);
        if (hover(x, y, bw, bh)) Ui.round(c, x, y, bw, bh, Math.min(8, bh / 2), 0x22FFFFFF);
        Ui.centered(c, fit(label, bw - 8, Ui.Face.BOLD), x + bw / 2, y + bh / 2, Ui.Face.BOLD, text);
        area(id, x, y, bw, bh, click);
    }

    /** Zeile mit Text links und Wert rechts, klickbar. */
    public void row(DrawContext c, String id, double x, double y, double rw, String label, String value, Runnable click) {
        if (hover(x, y, rw, ROW)) Ui.round(c, x + 2, y + 2, rw - 4, ROW - 4, 6, 0x14FFFFFF);
        Ui.text(c, label, x + 10, y + ROW / 2, Ui.Face.BODY, Ui.TEXT);
        Ui.right(c, value, x + rw - 10, y + ROW / 2, Ui.Face.BODY, Ui.GRAY);
        area(id, x, y, rw, ROW, click);
    }

    /** Textfeld; allowed ist ein Muster für einzelne Zeichen. */
    public void field(DrawContext c, String id, double x, double y, double fw, String value, String hint,
                      String allowed, int max, Consumer<String> set, Runnable enter) {
        if (focus.equals(id)) typing = new Typing(value, allowed, max, set, enter);
        boolean active = focus.equals(id);
        if (active) Ui.round(c, x - 1.5, y - 1.5, fw + 3, 21, 7.5, 0x990A84FF);
        if (active) Ui.round(c, x, y, fw, 18, 6, 0xFF3A3A3E);
        else Ui.round(c, x, y, fw, 18, 6, FIELD);
        String shown = value;
        while (!shown.isEmpty() && Ui.width(shown, Ui.Face.BODY) > fw - 14) shown = shown.substring(1);
        if (value.isEmpty()) Ui.text(c, hint, x + 6, y + 9, Ui.Face.BODY, 0xFFA0A0A6);
        else Ui.text(c, shown, x + 6, y + 9, Ui.Face.BODY, Ui.TEXT);
        if (active && System.currentTimeMillis() / 500 % 2 == 0) {
            Ui.rect(c, x + 6 + (shown.isEmpty() ? 0 : Ui.width(shown, Ui.Face.BODY)), y + 4, 1, 10, Ui.BLUE);
        }
        area("field-" + id, x, y, fw, 18, () -> focus = id);
    }

    public static String fit(String text, double max, Ui.Face face) {
        if (Ui.width(text, face) <= max) return text;
        String t = text;
        while (t.length() > 1 && Ui.width(t + "\u2026", face) > max) t = t.substring(0, t.length() - 1);
        return t + "\u2026";
    }

    public void area(String id, double x, double y, double aw, double ah, Runnable click) {
        areas.add(new Area(id, x, y, aw, ah, click, null));
    }

    public boolean hover(double x, double y, double aw, double ah) {
        return dragging == null && mx >= x && mx < x + aw && my >= y && my < y + ah;
    }

    /** Weiche Bewegung zum Ziel. */
    private double move(String id, double target) {
        double v = motion.getOrDefault(id, target);
        v += (target - v) * step;
        if (Math.abs(target - v) < 0.005) v = target;
        motion.put(id, v);
        return v;
    }

    // ---------------------------------------------------------------- Eingaben

    private void show(int index) {
        selected = index;
        picker = "";
        view = "friend";
    }

    private void open(String id) {
        view = id;
        picker = "";
        scroll = 0;
        focus = "";
    }

    private void addTypedName() {
        int before = config.friends.size();
        config.addFriend(typedName);
        typedName = "";
        if (config.friends.size() > before) {
            show(config.friends.size() - 1);
            scroll = Double.MAX_VALUE; // neuer Eintrag steht unten
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return false;
        focus = "";
        for (Area a : List.copyOf(areas)) {
            if (!a.has(click.x(), click.y())) continue;
            if (a.drag != null) {
                dragging = a;
                drag(click);
            } else {
                a.click.run();
            }
            return true;
        }
        return false;
    }

    private void drag(Click click) {
        dragging.drag.to(Math.clamp((click.x() - dragging.x) / dragging.w, 0.0, 1.0),
                Math.clamp((click.y() - dragging.y) / dragging.h, 0.0, 1.0));
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging == null) return false;
        drag(click);
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        boolean side = mouseX <= x0 + SIDE + 6;
        if (page() != null && !side) page().scroll(vertical);
        else if (side == PAGES.isEmpty()) scroll -= vertical * ITEM;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (typing != null) {
            if (input.getKeycode() == KEY_BACKSPACE) {
                if (!typing.value.isEmpty()) set(typing.value.substring(0, typing.value.length() - 1));
                return true;
            }
            if (input.isEnter()) {
                typing.enter.run();
                return true;
            }
            if (input.isPaste()) {
                client.keyboard.getClipboard().chars().forEach(this::type);
                return true;
            }
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (typing == null || !input.isValidChar()) return false;
        input.asString().chars().forEach(this::type);
        return true;
    }

    private void type(int ch) {
        String letter = String.valueOf((char) ch);
        if (ch >= 32 && typing.value.length() < typing.max && letter.matches(typing.allowed)) set(typing.value + letter);
    }

    private void set(String value) {
        typing.set.accept(value);
        typing = new Typing(value, typing.allowed, typing.max, typing.set, typing.enter);
    }

    @Override
    public void close() {
        addTypedName();
        config.save();
        PAGES.forEach(Page::closed);
        super.close();
        Ui.free();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
