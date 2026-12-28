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
    private static final int EDGE = 24;
    private static final int LIVE = 0xFFFF2020;
    private static final int OLD = 0xFFA04848;

    private Marker() { }

    static void render(DrawContext context, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        Waypoint w = FreundWaypoint.received;
        if (w == null || client.player == null || client.options.hudHidden) return;
        int width = context.getScaledWindowWidth(), height = context.getScaledWindowHeight();

        if (!w.world().equals(FreundWaypoint.world(client))) {
            String text = w.name() + " ist in " + w.world().replace("minecraft:", "")
                    + ": " + w.x() + " " + w.y() + " " + w.z();
            label(context, client, text, width / 2, 26);
            return;
        }

        Camera camera = client.gameRenderer.getCamera();
        Vec3d eye = ((CameraAccessor) camera).freundwaypoint$getPos();
        // sichtbar für das Spiel: flüssig mitlaufen, sonst letzte bekannte Stelle
        AbstractClientPlayerEntity friend = FreundWaypoint.findFriend(client);
        Vec3d at = friend != null ? friend.getLerpedPos(counter.getTickProgress(true)).add(0, friend.getHeight() + 0.8, 0)
                : new Vec3d(w.x() + 0.5, w.y() + 1.0, w.z() + 0.5);
        // in Kamera-Koordinaten: x rechts, y oben, -z nach vorne
        Vector3f v = new Vector3f((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z));
        v.rotate(new Quaternionf(camera.getRotation()).conjugate());

        double fov = ((GameRendererInvoker) client.gameRenderer).freundwaypoint$getFov(camera, counter.getTickProgress(true), true);
        double scale = height / 2.0 / Math.tan(Math.toRadians(fov) / 2.0);
        double depth = Math.max(0.05, Math.abs(v.z));
        double dx = v.x / depth * scale, dy = -v.y / depth * scale;

        // außerhalb des Bildes oder hinter dir: an den Rand schieben
        double maxX = width / 2.0 - EDGE, maxY = height / 2.0 - EDGE;
        double over = Math.max(Math.abs(dx) / maxX, Math.abs(dy) / maxY);
        if (v.z >= 0 && over < 1) {
            if (over < 0.001) { dy = maxY; over = 1; }
            dx /= over;
            dy /= over;
        } else if (over > 1) {
            dx /= over;
            dy /= over;
        }
        int x = (int) Math.round(width / 2.0 + dx), y = (int) Math.round(height / 2.0 + dy);

        long age = (System.currentTimeMillis() - FreundWaypoint.receivedAt) / 1000;
        int color = age < 40 ? LIVE : OLD;
        for (int i = 0; i <= 5; i++) { // Raute
            context.fill(x - i, y - 6 + i, x + i + 1, y - 5 + i, 0xFF000000);
            context.fill(x - i, y + 5 - i, x + i + 1, y + 6 - i, 0xFF000000);
        }
        for (int i = 0; i <= 3; i++) {
            context.fill(x - i, y - 4 + i, x + i + 1, y - 3 + i, color);
            context.fill(x - i, y + 3 - i, x + i + 1, y + 4 - i, color);
        }
        int distance = (int) Math.round(Math.sqrt(client.player.squaredDistanceTo(w.x() + 0.5, w.y(), w.z() + 0.5)));
        label(context, client, w.name() + " - " + distance + " m" + (friend != null ? "" : " (vor " + age + " s)"), x, y > 24 ? y - 17 : y + 9);
    }

    private static void label(DrawContext context, MinecraftClient client, String text, int x, int y) {
        int w = client.textRenderer.getWidth(text);
        int left = Math.max(2, Math.min(x - w / 2, context.getScaledWindowWidth() - w - 2));
        context.fill(left - 2, y - 1, left + w + 1, y + 9, 0x90000000);
        context.drawTextWithShadow(client.textRenderer, text, left, y, 0xFFFFFFFF);
    }
}
