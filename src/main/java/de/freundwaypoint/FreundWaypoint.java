package de.freundwaypoint;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Lässt die eingetragenen Freunde leuchten und zeigt Markierungen, die live mitlaufen. */
public final class FreundWaypoint implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("FreundWaypoint");
    private static final int KEY_0 = 48;
    private static final int KEY_SZ = 45; // ß auf deutscher Tastatur

    private static final int GAP_TICKS = 20;            // höchstens eine Nachricht pro Sekunde, egal an wen
    private static final int OFFLINE_TICKS = 1200;      // Freund nicht in der Spielerliste: nur jede Minute
    private static final int REFRESH_TICKS = 600;       // auch ohne Bewegung ab und zu ein Lebenszeichen
    private static final double MIN_MOVE = 1.5;

    public static Config config;
    /** Letzte bekannte Position je Freund. */
    public static final Map<String, Seen> SEEN = new LinkedHashMap<>();

    /** Jemand, der seinen Standort schickt, aber noch nicht eingetragen ist. */
    public static String request;

    /** Spieler, die auf dem Server anders heißen (Nickname): UUID -> eingetragener Name. */
    private static final Map<UUID, String> NICKS = new HashMap<>();
    private static final double NICK_RANGE = 64.0;

    private static final Map<String, Sent> SENT = new HashMap<>();
    private static long ticks;
    private static long lastMessage;

    /** Position eines Freundes; zwischen zwei Nachrichten gleitet die Markierung von from zur neuen Stelle. */
    public record Seen(Waypoint waypoint, long time, Vec3d from, long glide) {
        private static final double JUMP = 400.0; // so weit weg war es ein Teleport

        static Seen now(Waypoint w) {
            return new Seen(w, System.currentTimeMillis(), target(w), 0);
        }

        static Seen after(Seen last, Waypoint w) {
            if (last == null || !last.waypoint.world().equals(w.world())
                    || last.position().distanceTo(target(w)) > JUMP) return now(w);
            long now = System.currentTimeMillis();
            return new Seen(w, now, last.position(), Math.clamp(now - last.time, 200, 5000));
        }

        private static Vec3d target(Waypoint w) {
            return new Vec3d(w.x() + 0.5, w.y(), w.z() + 0.5);
        }

        /** Gerade angezeigte Stelle (Füße). */
        public Vec3d position() {
            double part = glide <= 0 ? 1.0 : Math.min(1.0, (System.currentTimeMillis() - time) / (double) glide);
            return from.lerp(target(waypoint), part);
        }
    }

    private record Sent(Waypoint waypoint, long tick, boolean near) { }

    @Override
    public void onInitializeClient() {
        config = Config.load();
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("freundwaypoint", "main"));
        KeyBinding share = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.freundwaypoint.share", InputUtil.Type.KEYSYM, KEY_0, category));
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.freundwaypoint.menu", InputUtil.Type.KEYSYM, KEY_SZ, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            ticks++;
            // Position merken, damit die Markierung bleibt, wenn der Server jemanden nicht mehr schickt
            findNicknames(client);
            for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
                String name = friendName(player);
                if (name != null) SEEN.put(name, Seen.now(new Waypoint(name, player.getBlockX(), player.getBlockY(),
                        player.getBlockZ(), world(client), player.getId())));
            }
            while (share.wasPressed()) toggle(client);
            while (menu.wasPressed()) client.setScreen(new MenuScreen());
            if (config.sharing) shareWithFriends(client);
        });

        // Die Nachrichten der Mod werden gelesen und aus dem Chat ausgeblendet
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !handle(message));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> !handle(message));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            SEEN.clear();
            SENT.clear();
            NICKS.clear();
            request = null;
            lastMessage = ticks + 60; // nach dem Beitreten kurz warten
        });
        HudElementRegistry.addLast(Identifier.of("freundwaypoint", "marker"), Marker::render);
    }

    public static boolean isFriend(Entity entity) {
        return friendName(entity) != null;
    }

    public static boolean isGlowing(Entity entity) {
        String name = friendName(entity);
        return name != null && config.style(name).mode != Config.Mode.WAYPOINT;
    }

    /** Eingetragener Name dieses Spielers oder null. */
    public static String friendName(Entity entity) {
        if (config == null || !(entity instanceof PlayerEntity player)
                || entity == MinecraftClient.getInstance().player) return null;
        String name = config.match(player.getGameProfile().name());
        if (name != null) return name;
        String nick = NICKS.get(player.getUuid());
        return nick == null ? null : config.match(nick);
    }

    static AbstractClientPlayerEntity findPlayer(MinecraftClient client, String name) {
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (name.equals(friendName(player))) return player;
        }
        return null;
    }

    /** Heißt ein Freund auf dem Server anders, wird er über seine Spielernummer und Position erkannt. */
    private static void findNicknames(MinecraftClient client) {
        for (var entry : SEEN.entrySet()) {
            Waypoint w = entry.getValue().waypoint();
            if (w.id() < 0 || !w.world().equals(world(client)) || config.match(entry.getKey()) == null) continue;
            if (client.world.getEntityById(w.id()) instanceof AbstractClientPlayerEntity player && player != client.player
                    && friendName(player) == null
                    && player.squaredDistanceTo(w.x(), w.y(), w.z()) < NICK_RANGE * NICK_RANGE
                    && findPlayer(client, entry.getKey()) == null) {
                NICKS.put(player.getUuid(), entry.getKey());
            }
        }
    }

    /** Anfrage annehmen: eintragen und den eigenen Standort zurückschicken. */
    static void accept() {
        config.addFriend(request);
        config.sharing = true;
        config.save();
        request = null;
    }

    static void toggle(MinecraftClient client) {
        if (!config.sharing && config.friends.isEmpty()) {
            client.setScreen(new MenuScreen());
            return;
        }
        config.sharing = !config.sharing;
        config.save(); // bleibt auch nach einem Neustart so
        if (config.sharing) SENT.clear();
        info(client, "Standort für " + String.join(", ", config.friends) + ": " + (config.sharing ? "§aAN" : "§cAUS"));
    }

    private static void shareWithFriends(MinecraftClient client) {
        if (ticks - lastMessage < GAP_TICKS) return;
        Waypoint here = new Waypoint(client.getSession().getUsername(), client.player.getBlockX(),
                client.player.getBlockY(), client.player.getBlockZ(), world(client), client.player.getId());
        String next = null;
        long oldest = Long.MAX_VALUE;
        for (String friend : config.friends) {
            // In der Nähe läuft die Markierung über den Server, dann reicht ab und zu ein Lebenszeichen
            boolean near = findPlayer(client, friend) != null;
            Sent sent = SENT.get(friend);
            long at = sent == null ? Long.MIN_VALUE : sent.tick();
            if (sent != null) {
                long age = ticks - at;
                boolean online = client.player.networkHandler.getPlayerListEntry(friend) != null;
                if (age < (online ? config.interval * 20 : OFFLINE_TICKS)) continue;
                boolean changed = near != sent.near() || here.id() != sent.waypoint().id()
                        || !near && moved(sent.waypoint(), here);
                if (age < REFRESH_TICKS && !changed) continue;
            }
            if (next == null || at < oldest) { // wer am längsten wartet, ist dran
                next = friend;
                oldest = at;
            }
        }
        if (next == null) return;
        SENT.put(next, new Sent(here, ticks, findPlayer(client, next) != null));
        lastMessage = ticks;
        client.player.networkHandler.sendChatCommand(config.line(next, here.text()));
    }

    private static boolean moved(Waypoint a, Waypoint b) {
        double x = a.x() - b.x(), y = a.y() - b.y(), z = a.z() - b.z();
        return !a.world().equals(b.world()) || x * x + y * y + z * z > MIN_MOVE * MIN_MOVE;
    }

    static String world(MinecraftClient client) {
        return client.world.getRegistryKey().getValue().toString();
    }

    /** true, wenn es eine Nachricht dieser Mod war. */
    private static boolean handle(Text message) {
        String plain = Formatting.strip(message.getString());
        Waypoint waypoint = plain == null ? null : Waypoint.parse(plain);
        if (waypoint == null) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (waypoint.name().equalsIgnoreCase(client.getSession().getUsername())) return true; // eigenes Echo
        String name = config.match(waypoint.name());
        if (name == null) { // noch nicht eingetragen: nachfragen statt einfach anzeigen
            if (!waypoint.name().equalsIgnoreCase(request)) {
                request = waypoint.name();
                if (client.player != null) client.player.sendMessage(Text.literal("§c[Freund-Waypoint] §f" + request
                        + " will dir zeigen, wo er ist. Drück ß und klick auf Annehmen."), false);
            }
            return true;
        }
        if (!SEEN.containsKey(name)) info(client, name + " ist jetzt markiert");
        SEEN.put(name, Seen.after(SEEN.get(name), waypoint));
        return true;
    }

    private static void info(MinecraftClient client, String text) {
        if (client.player != null) client.player.sendMessage(Text.literal(text), true);
    }
}
