package de.elytrascanner;

import de.freundwaypoint.MenuScreen;
import de.freundwaypoint.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Seiten des Queue Bots im gemeinsamen Menü. */
final class QueuePages {
    private static final double ROW = MenuScreen.ROW;

    private QueuePages() { }

    static void register() {
        MenuScreen.PAGES.addAll(List.of(new Bot(), new Wanted(), new Discord(), new Sight()));
    }

    private static Path folder() {
        return MinecraftClient.getInstance().runDirectory.toPath();
    }

    private abstract static class Base implements MenuScreen.Page {
        private final String id, title;
        private final int color;

        Base(String id, String title, int color) {
            this.id = id;
            this.title = title;
            this.color = color;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String title() {
            return title;
        }

        @Override
        public int color() {
            return color;
        }
    }

    // ---------------------------------------------------------------- Bot

    private static final class Bot extends Base {
        private boolean loaded;

        Bot() {
            super("bot", "Bot", 0xFF0A84FF);
        }

        @Override
        public void render(MenuScreen ui, DrawContext c, double x, double y0, double inner, double h) {
            Path pause = folder().resolve("config/queue-pause.txt");
            if (!loaded) {
                Pace.load(pause);
                loaded = true;
            }
            ui.header(c, x, inner, "Bot");
            Ui.text(c, Leave.hunt ? "Sucht, bis ein Gegner passt, und tritt dann gegen ihn an." : "Schaut nur in die Inventare und sucht weiter.", x, y0 + 36, Ui.Face.SMALL, Ui.GRAY);

            double y = y0 + 48;
            Ui.round(c, x, y, inner, ROW * 2 + 2, 8, MenuScreen.CARD);
            Ui.text(c, "Modus", x + 10, y + ROW / 2, Ui.Face.BODY, Ui.TEXT);
            ui.segments(c, "mode", x + inner - 156, y + 2.5, 153, new String[]{"Nur scannen", "RTP"},
                    Leave.hunt ? 1 : 0, i -> Leave.hunt = i == 1);
            Ui.line(c, x + 10, y + ROW, inner - 10);
            Ui.text(c, "Nur gegen", x + 10, y + ROW * 1.5 + 1, Ui.Face.BODY, Leave.hunt ? Ui.TEXT : Ui.GRAY);
            ui.field(c, "target", x + inner - 156, y + ROW + 3, 153, Leave.target, "jeder mit den Items", "[.a-zA-Z0-9_]", 17, v -> {
                if (v.matches("[.]?[a-zA-Z0-9_]{0,16}")) Leave.target = v;
            }, () -> { });

            y += ROW * 2 + 11;
            Ui.round(c, x, y, inner, ROW, 8, MenuScreen.CARD);
            ui.slider(c, "pause", x, y, inner, "Pause danach", String.format(Locale.GERMANY, "%.1f s", Pace.tenths / 10.0),
                    Pace.tenths / 100.0, v -> {
                        int tenths = Pace.value(v);
                        if (tenths != Pace.tenths) Pace.save(pause, tenths);
                    });

            ui.button(c, "start", x, y0 + h - 40, inner, 26, "Bot starten", Ui.GREEN, 0xFF06330F, () -> {
                MinecraftClient client = MinecraftClient.getInstance();
                ui.close();
                ElytraScannerClient.scanner.start(client);
            });
            if (Leave.hunt) {
                StringBuilder names = new StringBuilder();
                for (Map.Entry<String, Integer> e : ElytraScannerClient.config.wanted.entrySet()) {
                    if (!names.isEmpty()) names.append(", ");
                    names.append(e.getValue()).append("x ").append(Wanted.stack(e.getKey()).getName().getString());
                }
                String need = !Leave.target.isEmpty() ? "Gesucht: " + Leave.target
                        : names.isEmpty() ? "Wähle links bei Items aus, was der Gegner haben muss." : "Muss haben: " + names;
                Ui.text(c, MenuScreen.fit(need, inner - 6, Ui.Face.SMALL), x + 3, y + ROW + 11, Ui.Face.SMALL, Ui.GRAY);
            }
            Ui.centered(c, "Mit U stoppst du ihn wieder.", x + inner / 2, y0 + h - 50, Ui.Face.SMALL, Ui.GRAY);
        }

        @Override
        public void closed() {
            ElytraScannerClient.config.rtpMode = Leave.hunt;
            ElytraScannerClient.config.rtpTarget = Leave.target;
            ElytraScannerClient.config.save();
        }
    }

    // ---------------------------------------------------------------- Items

    private static final class Wanted extends Base {
        private static final double CELL = 20;
        private final List<ItemStack> all = new ArrayList<>();
        private final List<ItemStack> shown = new ArrayList<>();
        private String query = "", filtered, active;
        private double scroll;

        Wanted() {
            super("items", "Items", 0xFFFF9F0A);
        }

        private static String id(ItemStack stack) {
            return Registries.ITEM.getId(stack.getItem()).toString();
        }

        private static ItemStack stack(String id) {
            Identifier key = Identifier.tryParse(id);
            return new ItemStack(key == null ? Items.AIR : Registries.ITEM.get(key));
        }

        private void filter() {
            if (query.equals(filtered)) return;
            filtered = query;
            scroll = 0;
            if (all.isEmpty()) for (Item item : Registries.ITEM) if (item != Items.AIR) all.add(new ItemStack(item));
            String q = query.toLowerCase(Locale.ROOT).trim();
            shown.clear();
            for (ItemStack s : all) {
                if (s.getName().getString().toLowerCase(Locale.ROOT).contains(q)
                        || Registries.ITEM.getId(s.getItem()).getPath().replace('_', ' ').contains(q.replace('_', ' '))) shown.add(s);
            }
        }

        private void click(String id) {
            Map<String, Integer> wanted = ElytraScannerClient.config.wanted;
            wanted.putIfAbsent(id, 1);
            active = id;
        }

        @Override
        public void render(MenuScreen ui, DrawContext c, double x, double y0, double inner, double h) {
            Map<String, Integer> wanted = ElytraScannerClient.config.wanted;
            filter();
            if (active == null || !wanted.containsKey(active)) active = wanted.isEmpty() ? null : wanted.keySet().iterator().next();

            ui.header(c, x, inner, "Items");
            ui.field(c, "search", x, y0 + 36, inner, query, "Item suchen", "[^\\p{Cntrl}]", 40, v -> query = v, () -> { });

            // Raster mit allen Items
            int columns = (int) (inner / CELL);
            double cell = inner / columns, top = Math.ceil(y0 + 59), space = Math.floor(y0 + h - 64 - top);
            double most = Math.max(0, Math.ceil(shown.size() / (double) columns) * CELL - space);
            scroll = Math.clamp(scroll, 0.0, most);
            ItemStack over = null;
            c.enableScissor((int) x - 1, (int) top, (int) Math.ceil(x + inner) + 1, (int) (top + space));
            for (int i = (int) (scroll / CELL) * columns; i < shown.size(); i++) {
                double cx = x + i % columns * cell, cy = top + i / columns * CELL - scroll;
                if (cy >= top + space) break;
                ItemStack s = shown.get(i);
                String id = id(s);
                double visible = Math.max(cy, top), part = Math.min(cy + CELL, top + space) - visible;
                boolean hot = ui.hover(cx, visible, cell, part);
                if (hot) over = s;
                Ui.round(c, cx + 0.5, cy + 0.5, cell - 1, CELL - 1, 5, wanted.containsKey(id) ? Ui.BLUE : hot ? 0x40FFFFFF : 0x14FFFFFF);
                c.drawItem(s, (int) Math.round(cx + (cell - 16) / 2), (int) Math.round(cy + 2));
                ui.area("item-" + id, cx, visible, cell, part, () -> click(id));
            }
            c.disableScissor();
            if (most > 0) {
                double bar = Math.max(12, space * space / (most + space));
                Ui.round(c, x + inner + 3, top + scroll / most * (space - bar), 2.5, bar, 1.25, 0x66FFFFFF);
            }

            // Auswahl mit Anzahl
            double y = y0 + h - 58;
            Ui.round(c, x, y, inner, 46, 8, MenuScreen.CARD);
            if (active == null) {
                Ui.centered(c, over != null ? over.getName().getString() : "Klick oben die Items an, die der Gegner haben muss.",
                        x + inner / 2, y + 23, Ui.Face.SMALL, Ui.GRAY);
                return;
            }
            double ix = x + 5;
            for (Map.Entry<String, Integer> e : List.copyOf(wanted.entrySet())) {
                if (ix + CELL > x + inner - 4) break;
                String id = e.getKey();
                if (id.equals(active)) Ui.round(c, ix, y + 3, CELL, CELL, 5, 0x55FFFFFF);
                c.drawItem(stack(id), (int) Math.round(ix + 2), (int) Math.round(y + 5));
                String n = String.valueOf(e.getValue());
                double nw = Ui.width(n, Ui.Face.SMALL) + 5;
                Ui.round(c, ix + CELL - nw + 1, y + 15, nw, 8.5, 4.2, 0xE0101012);
                Ui.text(c, n, ix + CELL - nw + 3.5, y + 19.3, Ui.Face.SMALL, Ui.TEXT);
                ui.area("chosen-" + id, ix, y + 3, CELL, CELL, () -> active = id);
                ix += CELL + 2;
            }
            Ui.line(c, x + 8, y + 25.5, inner - 16);
            String id = active;
            int count = wanted.get(id);
            String label = over != null ? over.getName().getString() : stack(id).getName().getString();
            Ui.text(c, MenuScreen.fit(label, inner - 146, Ui.Face.BODY), x + 10, y + 36, Ui.Face.BODY, over != null ? Ui.GRAY : Ui.TEXT);
            double bx = x + inner - 128;
            ui.button(c, "less", bx, y + 28.5, 18, 15, "\u2013", 0x33FFFFFF, Ui.TEXT, () -> wanted.put(id, Math.max(1, count - 1)));
            ui.field(c, "count", bx + 21, y + 27, 28, String.valueOf(count), "1", "[0-9]", 4,
                    v -> wanted.put(id, v.isEmpty() ? 1 : Math.clamp(Long.parseLong(v), 1, 9999)), () -> { });
            ui.button(c, "more", bx + 52, y + 28.5, 18, 15, "+", 0x33FFFFFF, Ui.TEXT, () -> wanted.put(id, Math.min(9999, count + 1)));
            ui.button(c, "drop", bx + 74, y + 28.5, 50, 15, "Löschen", 0x33FF453A, 0xFFFF7A72, () -> wanted.remove(id));
        }

        @Override
        public void closed() { // die Liste aller Items nicht im Speicher behalten
            all.clear();
            shown.clear();
            filtered = null;
        }

        @Override
        public void scroll(double amount) {
            scroll -= amount * CELL;
        }
    }

    // ---------------------------------------------------------------- Discord

    private static final class Discord extends Base {
        private final String[] result = {"", ""};
        private final long[] until = new long[2];
        private boolean failed;

        Discord() {
            super("discord", "Discord", 0xFF5E5CE6);
        }

        @Override
        public void render(MenuScreen ui, DrawContext c, double x, double y0, double inner, double h) {
            Channels.load(folder());
            ui.header(c, x, inner, "Discord");
            Ui.text(c, "Schickt Bilder und Meldungen in deine Kanäle.", x, y0 + 36, Ui.Face.SMALL, Ui.GRAY);
            channel(ui, c, 0, "Alarm", Channels.main, "queue-discord.txt", x, y0 + 48, inner);
            channel(ui, c, 1, "Tracker", Channels.extra, "queue-elytra.txt", x, y0 + 48 + ROW * 2 + 11, inner);
            Ui.text(c, failed ? "Speichern hat nicht geklappt." : "Kopier den Webhook-Link in Discord und klick dann auf Einfügen.",
                    x + 3, y0 + 48 + ROW * 4 + 24, Ui.Face.SMALL, failed ? Ui.RED : Ui.GRAY);
        }

        private void channel(MenuScreen ui, DrawContext c, int n, String label, boolean on, String file, double x, double y, double inner) {
            Ui.round(c, x, y, inner, ROW * 2 + 2, 8, MenuScreen.CARD);
            ui.toggle(c, "channel" + n, x, y, inner, label, on, () -> failed = !Channels.change(n, 0));
            Ui.line(c, x + 10, y + ROW, inner - 10);
            boolean set = Files.exists(folder().resolve("config").resolve(file));
            Ui.text(c, "Webhook-Link", x + 10, y + ROW * 1.5 + 1, Ui.Face.BODY, Ui.TEXT);
            String state = System.currentTimeMillis() < until[n] ? result[n] : set ? "Eingerichtet" : "Fehlt";
            Ui.right(c, state, x + inner - 68, y + ROW * 1.5 + 1, Ui.Face.SMALL, set ? Ui.GREEN : Ui.GRAY);
            ui.button(c, "link" + n, x + inner - 62, y + ROW + 3.5, 56, 17, "Einfügen", Ui.BLUE, Ui.TEXT, () -> {
                boolean ok;
                try {
                    ok = DiscordButton.save(folder(), MinecraftClient.getInstance().keyboard.getClipboard(), n == 1);
                } catch (Exception e) {
                    ok = false;
                }
                result[n] = ok ? "Gespeichert" : "Kein gültiger Link";
                until[n] = System.currentTimeMillis() + 2500;
            });
        }
    }

    // ---------------------------------------------------------------- Sicht

    private static final class Sight extends Base {
        private static final String[] LABELS = {"Render-Distanz", "Entfernung für Spieler", "Distant Horizons"};
        private final String[] values = new String[3];
        private boolean saved;

        Sight() {
            super("view", "Sicht", 0xFF64D2FF);
        }

        /** "Chunks: 12" wird zu "12", Meldungen ohne Doppelpunkt bleiben. */
        private void read(int kind, boolean change) {
            String text = View.change(kind, change);
            int at = text.indexOf(": ");
            values[kind] = at < 0 ? kind == 2 ? "Nicht installiert" : text : text.substring(at + 2) + (kind == 0 ? " Chunks" : "");
        }

        @Override
        public void render(MenuScreen ui, DrawContext c, double x, double y0, double inner, double h) {
            Config config = ElytraScannerClient.config;
            ui.header(c, x, inner, "Sicht");
            Ui.text(c, "Wie weit du nach oben und unten sehen kannst.", x, y0 + 36, Ui.Face.SMALL, Ui.GRAY);
            double y = y0 + 48;
            Ui.round(c, x, y, inner, ROW, 8, MenuScreen.CARD);
            ui.slider(c, "sight", x, y, inner, "Weitsicht", (int) Weitsicht.blocks() + " m",
                    (Weitsicht.blocks() - Weitsicht.MIN) / (double) (Weitsicht.MAX - Weitsicht.MIN), v -> {
                        int blocks = Weitsicht.MIN + (int) Math.round(v * (Weitsicht.MAX - Weitsicht.MIN) / 50) * 50;
                        if (blocks == config.viewBlocks) return;
                        config.viewBlocks = blocks;
                        MinecraftClient client = MinecraftClient.getInstance();
                        if (client.world != null) client.worldRenderer.scheduleTerrainUpdate();
                    });
            y += ROW + 9;
            Ui.round(c, x, y, inner, ROW * 3, 8, MenuScreen.CARD);
            for (int i = 0; i < 3; i++) {
                int kind = i;
                if (values[i] == null) read(i, false);
                if (i > 0) Ui.line(c, x + 10, y + ROW * i, inner - 10);
                ui.row(c, "view" + i, x, y + ROW * i, inner, LABELS[i], values[i], () -> read(kind, true));
            }
            y += ROW * 3 + 9;
            Runtime vm = Runtime.getRuntime();
            double max = vm.maxMemory() / 1073741824.0, used = (vm.totalMemory() - vm.freeMemory()) / 1073741824.0;
            Ui.round(c, x, y, inner, 30, 8, MenuScreen.CARD);
            Ui.text(c, "RAM", x + 10, y + 11, Ui.Face.BODY, Ui.TEXT);
            Ui.text(c, String.format(Locale.GERMANY, "%.1f von %.1f GB", used, max), x + 36, y + 11, Ui.Face.SMALL, Ui.GRAY);
            double part = Math.clamp(used / max, 0.0, 1.0), bar = inner - 104;
            Ui.round(c, x + 10, y + 21, bar, 3, 1.5, 0x33FFFFFF);
            Ui.round(c, x + 10, y + 21, Math.max(3, bar * part), 3, 1.5, part > 0.85 ? Ui.RED : part > 0.65 ? 0xFFFF9F0A : Ui.GREEN);
            ui.button(c, "save-ram", x + inner - 86, y + 6, 78, 18, saved ? "Erledigt" : "RAM sparen", Ui.BLUE, Ui.TEXT, this::saveMemory);
        }

        /** Weniger Chunks laden; nur diese Einstellungen brauchen wirklich viel Speicher. */
        private void saveMemory() {
            var options = MinecraftClient.getInstance().options;
            if (options.getViewDistance().getValue() > 8) options.getViewDistance().setValue(8);
            if (options.getSimulationDistance().getValue() > 6) options.getSimulationDistance().setValue(6);
            options.write();
            // Distant Horizons auf den kleinsten Wert stellen, falls es installiert ist
            for (int i = 0; i < 6 && !View.change(2, false).contains(" 64 "); i++) {
                if (View.change(2, true).indexOf(": ") < 0) break;
            }
            for (int i = 0; i < 3; i++) read(i, false);
            System.gc();
            saved = true;
        }

        @Override
        public void closed() {
            saved = false;
            java.util.Arrays.fill(values, null); // kann in den Minecraft-Optionen geändert werden
        }
    }
}
