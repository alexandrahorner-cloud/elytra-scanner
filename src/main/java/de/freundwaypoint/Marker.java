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

    private Marker() { }

    static void render(DrawContext context, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        int line = 0; // Freunde in anderen Welten stehen oben untereinander
        for (var entry : FreundWaypoint.SEEN.entrySet()) {
            if (FreundWaypoint.config.match(entry.getKey()) == null) continue; // inzwischen ausgetragen
            if (FreundWaypoint.config.style(entry.getKey()).mode == Config.Mode.GLOW) continue;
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
            label(context, client, text, width / 2, 26 + line * 12, 1.0f);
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
        int x = (int) Math.round(width / 2.0 + dx), y = (int) Math.round(height / 2.0 + dy);

        long age = (System.currentTimeMillis() - seen.time()) / 1000;
        int rgb = FreundWaypoint.config.style(name).color.rgb;
        int color = 0xFF000000 | (age < 40 ? rgb : (rgb >> 1) & 0x7F7F7F); // alte Position: dunkler

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(size, size);
        for (int i = 0; i <= 5; i++) { // Raute
            context.fill(-i, -6 + i, i + 1, -5 + i, 0xFF000000);
            context.fill(-i, 5 - i, i + 1, 6 - i, 0xFF000000);
        }
        for (int i = 0; i <= 3; i++) {
            context.fill(-i, -4 + i, i + 1, -3 + i, color);
            context.fill(-i, 3 - i, i + 1, 4 - i, color);
        }
        context.getMatrices().popMatrix();

        int distance = (int) Math.round(Math.sqrt(client.player.squaredDistanceTo(friend != null ? friend.getLerpedPos(1.0f) : seen.position())));
        label(context, client, name + " - " + distance + " m" + (friend != null || age < 10 ? "" : " (vor " + age + " s)"), x, y > 24 * size ? Math.round(y - 17 * size) : Math.round(y + 9 * size), size);
        return true;
    }

    private static void label(DrawContext context, MinecraftClient client, String text, int x, int y, float size) {
        int w = client.textRenderer.getWidth(text);
        float left = Math.max(2, Math.min(x - w * size / 2, context.getScaledWindowWidth() - w * size - 2));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(left, y);
        context.getMatrices().scale(size, size);
        context.fill(-2, -1, w + 1, 9, 0x90000000);
        context.drawTextWithShadow(client.textRenderer, text, 0, 0, 0xFFFFFFFF);
        context.getMatrices().popMatrix();
    }
}
