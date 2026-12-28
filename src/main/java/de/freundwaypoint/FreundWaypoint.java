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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Lässt die eingetragenen Freunde leuchten und zeigt Markierungen, die live mitlaufen. */
public final class FreundWaypoint implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("FreundWaypoint");
    private static final int KEY_0 = 48;
    private static final int KEY_SZ = 45; // ß auf deutscher Tastatur

    private static final int SEND_TICKS = 20;           // jede Sekunde
    private static final double MAX_DISTANCE = 10_000;  // weiter weg: Waypoint löschen
    private static final long MAX_AGE = 120_000;        // so lange nichts gehört: Waypoint löschen
    private static final Pattern OLD_MESSAGE = Pattern.compile("\\[WP] \\.?\\w{3,16} -?\\d+ -?\\d+ -?\\d+ \\S+");

    public static Config config;
    /** Letzte bekannte Position je Freund. */
    public static final Map<String, Seen> SEEN = new LinkedHashMap<>();

    /** Jemand, der seinen Standort schickt, aber noch nicht eingetragen ist. */
    public static String request;

    /** Spieler, die auf dem Server anders heißen (Nickname): UUID -> eingetragener Name. */
    private static final Map<UUID, String> NICKS = new HashMap<>();
    private static final double NICK_RANGE = 64.0;

    /** Zeitstempel der letzten Nachricht je Absender, gegen doppelte und alte Nachrichten. */
    private static final Map<String, Long> LAST = new HashMap<>();
    private static Relay relay;
    private static String relayCode = "";
    private static int ticks;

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

    @Override
    public void onInitializeClient() {
        config = Config.load();
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("freundwaypoint", "main"));
        KeyBinding share = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.freundwaypoint.share", InputUtil.Type.KEYSYM, KEY_0, category));
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.freundwaypoint.menu", InputUtil.Type.KEYSYM, KEY_SZ, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            updateRelay(client);
            if (client.player == null) return;
            ticks++;
            // Position merken, damit die Markierung bleibt, wenn der Server jemanden nicht mehr schickt
            findNicknames(client);
            for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
                String name = friendName(player);
                if (name != null) SEEN.put(name, Seen.now(new Waypoint(name, player.getBlockX(), player.getBlockY(),
                        player.getBlockZ(), world(client), player.getId(), 0, server(client))));
            }
            while (share.wasPressed()) toggle(client);
            while (menu.wasPressed()) client.setScreen(new MenuScreen());
            SEEN.values().removeIf(seen -> gone(client, seen));
            if (config.sharing && relay != null && ticks % SEND_TICKS == 0) relay.send(own(client).text());
        });

        // Koordinaten von Freunden mit einer alten Version nicht im Chat anzeigen
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !isOldMessage(message));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> !isOldMessage(message));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            SEEN.clear();
            LAST.clear();
            NICKS.clear();
            request = null;
        });
        HudElementRegistry.addLast(Identifier.of("freundwaypoint", "marker"), Marker::render);
    }

    public static boolean isFriend(Entity entity) {
        return friendName(entity) != null;
    }

    public static boolean isGlowing(Entity entity) {
        String name = friendName(entity);
        return name != null && config.style(name).glow;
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

    /** Anfrage annehmen: eintragen und den eigenen Standort auch schicken. */
    static void accept() {
        config.addFriend(request);
        config.sharing = true;
        config.save();
        request = null;
    }

    static void toggle(MinecraftClient client) {
        if (!config.sharing && config.cleanCode().isEmpty()) {
            if (client.currentScreen == null) client.setScreen(new MenuScreen());
            info(client, "Trag zuerst einen Freundes-Code ein");
            return;
        }
        config.sharing = !config.sharing;
        config.save(); // bleibt auch nach einem Neustart so
        info(client, "Meine Position zeigen: " + (config.sharing ? "§aAN" : "§cAUS"));
    }

    /** Verbindung passend zum Code auf- und abbauen, nur solange man auf einem Server ist. */
    private static void updateRelay(MinecraftClient client) {
        // solange im Menü getippt wird, gilt noch der alte Code
        String code = client.player == null ? "" : client.currentScreen instanceof MenuScreen ? relayCode : config.cleanCode();
        if (code.equals(relayCode)) return;
        if (relay != null) relay.close();
        relayCode = code;
        LAST.clear();
        relay = code.isEmpty() ? null : new Relay(code, text -> client.execute(() -> receive(client, text)));
    }

    static boolean connected() {
        return relay != null && relay.connected();
    }

    public static Waypoint own(MinecraftClient client) {
        return new Waypoint(client.getSession().getUsername(), client.player.getBlockX(), client.player.getBlockY(),
                client.player.getBlockZ(), world(client), client.player.getId(), System.currentTimeMillis(), server(client));
    }

    private static boolean gone(MinecraftClient client, Seen seen) {
        if (System.currentTimeMillis() - seen.time() > MAX_AGE) return true;
        return seen.waypoint().world().equals(world(client))
                && client.player.squaredDistanceTo(seen.position()) > MAX_DISTANCE * MAX_DISTANCE;
    }

    /** Adresse ohne Port und Subdomain, damit play.beispiel.net und beispiel.net gleich sind. */
    private static String server(MinecraftClient client) {
        var entry = client.getCurrentServerEntry();
        if (entry == null || entry.address.isBlank()) return "-";
        String host = entry.address.toLowerCase(Locale.ROOT).replaceAll(":\\d+$", "").replaceAll("\\s|\\.$", "");
        if (host.matches("[\\d.]+")) return host;
        String[] parts = host.split("\\.");
        return parts.length < 2 ? host : parts[parts.length - 2] + "." + parts[parts.length - 1];
    }

    private static void receive(MinecraftClient client, String text) {
        Waypoint waypoint = Waypoint.parse(text);
        if (waypoint == null || client.player == null) return;
        if (waypoint.name().equalsIgnoreCase(client.getSession().getUsername())) return; // eigene Nachricht
        Long last = LAST.get(waypoint.name());
        if (last != null && waypoint.time() <= last) return;
        LAST.put(waypoint.name(), waypoint.time());
        if (!waypoint.server().equals(server(client))) return; // spielt woanders

        String name = config.match(waypoint.name());
        if (name == null) { // richtiger Code, aber noch nicht eingetragen: nachfragen
            if (!waypoint.name().equalsIgnoreCase(request)) {
                request = waypoint.name();
                client.player.sendMessage(Text.literal("§c[Freund-Waypoint] §f" + request
                        + " hat deinen Freundes-Code. Drück ß und klick auf Annehmen."), false);
            }
            return;
        }
        Seen seen = Seen.after(SEEN.get(name), waypoint);
        if (gone(client, seen)) SEEN.remove(name);
        else SEEN.put(name, seen);
    }

    static String world(MinecraftClient client) {
        return client.world.getRegistryKey().getValue().toString();
    }

    private static boolean isOldMessage(Text message) {
        String plain = Formatting.strip(message.getString());
        return plain != null && OLD_MESSAGE.matcher(plain).find();
    }

    private static void info(MinecraftClient client, String text) {
        if (client.player != null) client.player.sendMessage(Text.literal(text), true);
    }
}
