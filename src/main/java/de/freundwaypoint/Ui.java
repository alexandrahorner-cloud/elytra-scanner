package de.freundwaypoint;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Zeichnet glatte runde Formen und glatte Schrift in echten Bildschirm-Pixeln statt im Minecraft-Raster. */
public final class Ui {
    public static final int BLUE = 0xFF0A84FF, GREEN = 0xFF30D158, RED = 0xFFFF453A;
    public static final int TEXT = 0xFFFFFFFF, GRAY = 0xFFA8A8AE;

    public enum Face {
        BODY("body", 6.5), BOLD("bold", 6.5), SMALL("small", 5.4), TITLE("title", 9.1);

        final String id;
        final double cap; // Höhe der Großbuchstaben

        Face(String id, double cap) {
            this.id = id;
            this.cap = cap;
        }
    }

    interface Pixels {
        int argb(int x, int y);
    }

    /** Fertiger Text mit Breite, damit nicht in jedem Bild alles neu erzeugt wird. */
    private record Label(Text text, double width) { }

    private record LabelKey(String text, Face face, int detail) { }

    private static final int MAX_LABELS = 300;
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final Map<LabelKey, Label> LABELS = new HashMap<>();

    private Ui() { }

    public static int scale() {
        return Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
    }

    private static int px(double v) {
        return (int) Math.round(v * scale());
    }

    /** Textur in echter Pixelgröße, wird einmal erzeugt und behalten. */
    private static Identifier texture(String name, int w, int h, Pixels pixels) {
        return TEXTURES.computeIfAbsent(name + "_" + w + "_" + h, key -> {
            NativeImage image = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) image.setColorArgb(x, y, pixels.argb(x, y));
            Identifier id = Identifier.of("freundwaypoint", "ui/" + key);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> key, image));
            return id;
        });
    }

    private static Identifier circle(int radius) {
        return texture("circle", radius * 2, radius * 2, (x, y) -> {
            double d = Math.hypot(x + 0.5 - radius, y + 0.5 - radius);
            int alpha = (int) Math.round(255 * Math.clamp(radius - d + 0.5, 0.0, 1.0));
            return alpha << 24 | 0xFFFFFF;
        });
    }

    public static void round(DrawContext c, double x, double y, double w, double h, double r, int color) {
        int x0 = px(x), y0 = px(y), x1 = px(x + w), y1 = px(y + h);
        int radius = Math.min(px(r), Math.min(x1 - x0, y1 - y0) / 2);
        begin(c);
        if (radius <= 0) {
            c.fill(x0, y0, x1, y1, color);
        } else {
            Identifier id = circle(radius);
            int d = radius * 2;
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0, y0, 0, 0, radius, radius, d, d, color);
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x1 - radius, y0, radius, 0, radius, radius, d, d, color);
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0, y1 - radius, 0, radius, radius, radius, d, d, color);
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x1 - radius, y1 - radius, radius, radius, radius, radius, d, d, color);
            if (x1 - x0 > d) c.fill(x0 + radius, y0, x1 - radius, y1, color);
            if (y1 - y0 > d) {
                c.fill(x0, y0 + radius, x0 + radius, y1 - radius, color);
                c.fill(x1 - radius, y0 + radius, x1, y1 - radius, color);
            }
        }
        end(c);
    }

    public static void dot(DrawContext c, double cx, double cy, double r, int color) {
        // ein Stück statt vier, sonst bleibt bei ungeraden Breiten eine Naht
        int radius = Math.max(1, px(r)), d = radius * 2;
        begin(c);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, circle(radius), (int) Math.round(cx * scale()) - radius,
                (int) Math.round(cy * scale()) - radius, 0, 0, d, d, d, d, color);
        end(c);
    }

    public static void rect(DrawContext c, double x, double y, double w, double h, int color) {
        begin(c);
        c.fill(px(x), px(y), px(x + w), px(y + h), color);
        end(c);
    }

    /** Dünne Trennlinie, genau ein Pixel hoch. */
    public static void line(DrawContext c, double x, double y, double w) {
        begin(c);
        c.fill(px(x), px(y), px(x + w), px(y) + 1, 0x30FFFFFF);
        end(c);
    }

    public static void shadow(DrawContext c, double x, double y, double w, double h, double r) {
        for (int i = 7; i >= 1; i--) round(c, x - i, y - i + 3, w + i * 2, h + i * 2, r + i, 0x0C000000);
    }

    /** Dreieck nach rechts, wie die Play-Taste. */
    public static void play(DrawContext c, double x, double cy, double w, double h, int color) {
        int columns = Math.max(1, px(w));
        double half = h * scale() / 2, mid = cy * scale();
        begin(c);
        for (int i = 0; i < columns; i++) {
            double part = half * (1 - (i + 0.5) / columns);
            c.fill(px(x) + i, (int) Math.round(mid - part), px(x) + i + 1, (int) Math.round(mid + part), color);
        }
        end(c);
    }

    /** Spitze nach unten, für die Waypoint-Nadel. */
    public static void tip(DrawContext c, double cx, double y, double w, double h, int color) {
        int rows = Math.max(1, px(h));
        double half = w * scale() / 2, mid = cx * scale();
        begin(c);
        for (int i = 0; i < rows; i++) {
            double part = half * (1 - (i + 0.5) / rows);
            c.fill((int) Math.round(mid - part), px(y) + i, (int) Math.round(mid + part), px(y) + i + 1, color);
        }
        end(c);
    }

    public static void image(DrawContext c, String name, double x, double y, double w, double h, java.util.function.DoubleBinaryOperator color) {
        int pw = Math.max(1, px(x + w) - px(x)), ph = Math.max(1, px(y + h) - px(y));
        Identifier id = texture(name, pw, ph, (i, j) -> 0xFF000000 | (int) color.applyAsDouble((i + 0.5) / pw, (j + 0.5) / ph));
        begin(c);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, px(x), px(y), 0, 0, pw, ph, pw, ph, 0xFFFFFFFF);
        end(c);
    }

    /** Gibt Texturen und Texte wieder frei; was noch gebraucht wird, entsteht von selbst neu. */
    static void free() {
        var manager = MinecraftClient.getInstance().getTextureManager();
        TEXTURES.values().forEach(manager::destroyTexture);
        TEXTURES.clear();
        LABELS.clear();
    }

    private static Label label(String text, Face face, double size) {
        int detail = Math.clamp(Math.round(scale() * size), 1, 6);
        if (detail == 5) detail = 6; // Schriften gibt es in 1, 2, 3, 4 und 6
        LabelKey key = new LabelKey(text, face, detail);
        Label label = LABELS.get(key);
        if (label == null) {
            if (LABELS.size() >= MAX_LABELS) LABELS.clear();
            Text styled = Text.literal(text).setStyle(Style.EMPTY.withFont(
                    new StyleSpriteSource.Font(Identifier.of("freundwaypoint", face.id + "_" + detail))));
            label = new Label(styled, MinecraftClient.getInstance().textRenderer.getWidth(styled));
            LABELS.put(key, label);
        }
        return label;
    }

    public static double width(String text, Face face) {
        return label(text, face, 1).width;
    }

    /** Text links ab x, senkrecht mittig um cy. */
    public static void text(DrawContext c, String text, double x, double cy, Face face, int color) {
        text(c, text, x, cy, face, color, 1);
    }

    public static void text(DrawContext c, String text, double x, double cy, Face face, int color, double size) {
        double top = cy + face.cap * size / 2 - 7 * size; // Grundlinie liegt bei 7
        double s = scale();
        c.getMatrices().pushMatrix();
        c.getMatrices().translate((float) (Math.round(x * s) / s), (float) (Math.round(top * s) / s));
        c.getMatrices().scale((float) size, (float) size);
        c.drawText(MinecraftClient.getInstance().textRenderer, label(text, face, size).text, 0, 0, color, false);
        c.getMatrices().popMatrix();
    }

    public static void centered(DrawContext c, String text, double cx, double cy, Face face, int color) {
        text(c, text, cx - width(text, face) / 2, cy, face, color);
    }

    public static void right(DrawContext c, String text, double x, double cy, Face face, int color) {
        text(c, text, x - width(text, face), cy, face, color);
    }

    private static void begin(DrawContext c) {
        c.getMatrices().pushMatrix();
        c.getMatrices().scale(1.0f / scale(), 1.0f / scale());
    }

    private static void end(DrawContext c) {
        c.getMatrices().popMatrix();
    }

    public static int hsl(double hue, double sat, double light) {
        double c = (1 - Math.abs(2 * light - 1)) * sat, h = (hue % 360 + 360) % 360 / 60;
        double x = c * (1 - Math.abs(h % 2 - 1)), m = light - c / 2;
        double r = h < 1 || h >= 5 ? c : h < 2 || h >= 4 ? x : 0;
        double g = h >= 1 && h < 3 ? c : h < 1 || h >= 3 && h < 4 ? x : 0;
        double b = h >= 3 && h < 5 ? c : h >= 2 && h < 3 || h >= 5 ? x : 0;
        return (int) Math.round((r + m) * 255) << 16 | (int) Math.round((g + m) * 255) << 8 | (int) Math.round((b + m) * 255);
    }

    public static boolean bright(int rgb) {
        return (rgb >> 16 & 255) * 0.299 + (rgb >> 8 & 255) * 0.587 + (rgb & 255) * 0.114 > 160;
    }
}
