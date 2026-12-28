package de.freundwaypoint;

import de.freundwaypoint.mixin.CameraAccessor;
import de.freundwaypoint.mixin.GameRendererInvoker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Zeichnet die Markierung dort auf den Bildschirm, wo der Freund ist, auch durch Wände und über jede Entfernung. */
final class Marker {
    private static final int EDGE = 30;

    private Marker() { }

    static void render(DrawContext context, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        int line = 0; // Freunde in anderen Welten stehen oben untereinander
        for (var entry : FreundWaypoint.SEEN.entrySet()) {
            if (FreundWaypoint.config.match(entry.getKey()) == null) continue; // inzwischen ausgetragen
            if (!FreundWaypoint.config.style(entry.getKey()).waypoint) continue;
            if (!draw(context, client, counter, entry.getKey(), entry.getValue(), line)) line++;
        }
    }

    /** false, wenn der Freund in einer anderen Welt ist. */
    private static boolean draw(DrawContext context, MinecraftClient client, RenderTickCounter counter,
                                String name, FreundWaypoint.Seen seen, int line) {
        Waypoint w = seen.waypoint();
        int width = context.getScaledWindowWidth(), height = context.getScaledWindowHeight();

        if (!w.world().equals(FreundWaypoint.world(client))) {
            String text = name + " ist in " + w.world().replace("minecraft:", "")
                    + ": " + w.x() + " " + w.y() + " " + w.z();
            pill(context, text, "", width / 2.0, 30 + line * 18, 1);
            return false;
        }

        Camera camera = client.gameRenderer.getCamera();
        Vec3d eye = ((CameraAccessor) camera).freundwaypoint$getPos();
        // sichtbar für das Spiel: flüssig mitlaufen, sonst letzte bekannte Stelle
        AbstractClientPlayerEntity friend = FreundWaypoint.findPlayer(client, name);
        Vec3d at = friend != null ? friend.getLerpedPos(counter.getTickProgress(true)).add(0, friend.getHeight() + 0.8, 0)
                : seen.position().add(0, 2.6, 0); // über dem Kopf
        // in Kamera-Koordinaten: x rechts, y oben, -z nach vorne
        Vector3f v = new Vector3f((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z));
        v.rotate(new Quaternionf(camera.getRotation()).conjugate());

        double fov = ((GameRendererInvoker) client.gameRenderer).freundwaypoint$getFov(camera, counter.getTickProgress(true), true);
        double scale = height / 2.0 / Math.tan(Math.toRadians(fov) / 2.0);
        double depth = Math.max(0.05, Math.abs(v.z));
        double dx = v.x / depth * scale, dy = -v.y / depth * scale;

        // außerhalb des Bildes oder hinter dir: an den Rand schieben
        float size = FreundWaypoint.config.size / 100.0f;
        double edge = Math.min(EDGE * Math.max(1.0f, size), height / 4.0);
        double maxX = width / 2.0 - edge, maxY = height / 2.0 - edge;
        double over = Math.max(Math.abs(dx) / maxX, Math.abs(dy) / maxY);
        if (v.z >= 0 && over < 1) {
            if (over < 0.001) { dy = maxY; over = 1; }
            dx /= over;
            dy /= over;
        } else if (over > 1) {
            dx /= over;
            dy /= over;
        }
        double x = width / 2.0 + dx, y = height / 2.0 + dy;

        // Nadel: die Spitze zeigt auf den Kopf
        long age = (System.currentTimeMillis() - seen.time()) / 1000;
        int rgb = FreundWaypoint.config.style(name).waypointColor;
        boolean old = age >= 15;
        int color = 0xFF000000 | (old ? (rgb >> 1) & 0x7F7F7F : rgb); // alte Position: dunkler
        int ring = old ? 0xFFB0B0B0 : 0xFFFFFFFF;
        double r = 8 * size, cy = y - 12 * size;
        Ui.dot(context, x, cy + size, r + size, 0x40000000);
        Ui.tip(context, x, cy + r - 1.2 * size, 7 * size, 5 * size, ring);
        Ui.dot(context, x, cy, r, ring);
        Ui.dot(context, x, cy, 6.4 * size, color);
        String letter = name.replace(".", "").substring(0, 1).toUpperCase();
        if (size >= 0.6) Ui.text(context, letter, x - Ui.width(letter, Ui.Face.BOLD) * size / 2, cy, Ui.Face.BOLD,
                Ui.bright(color) ? 0xFF1C1C1F : 0xFFFFFFFF, size);

        double distance = Math.sqrt(client.player.squaredDistanceTo(friend != null ? friend.getLerpedPos(1.0f) : seen.position()));
        String info = Math.round(distance) + " m" + (friend != null || age < 5 ? "" : ", vor " + age + " s");
        double label = Math.max(size, 0.55); // Schrift bleibt lesbar, auch wenn die Nadel winzig ist
        double above = cy - r - 2.5 * size - 8.5 * label;
        pill(context, name, info, x, above > 9 * label ? above : y + 11 * label, label);
        return true;
    }

    private static void pill(DrawContext context, String name, String info, double cx, double cy, double size) {
        double nameWidth = Ui.width(name, Ui.Face.BOLD) * size;
        double infoWidth = info.isEmpty() ? 0 : Ui.width(info, Ui.Face.BODY) * size + 5 * size;
        double w = nameWidth + infoWidth + 14 * size, h = 15 * size;
        double left = Math.max(2, Math.min(cx - w / 2, context.getScaledWindowWidth() - w - 2));
        Ui.round(context, left, cy - h / 2, w, h, h / 2, 0xC01C1C1F);
        Ui.text(context, name, left + 7 * size, cy, Ui.Face.BOLD, 0xFFFFFFFF, size);
        if (!info.isEmpty()) Ui.text(context, info, left + 7 * size + nameWidth + 5 * size, cy, Ui.Face.BODY, 0xFFC7C7CC, size);
    }
}
