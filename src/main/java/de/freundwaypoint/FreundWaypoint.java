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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Lässt die eingetragenen Freunde rot leuchten und zeigt Markierungen, die live mitlaufen. */
public final class FreundWaypoint implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("FreundWaypoint");
    private static final int KEY_0 = 48;
    private static final int KEY_SZ = 45; // ß auf deutscher Tastatur

    private static final int SEND_TICKS = 100;          // je Freund alle 5 Sekunden, öfter wäre Spam
    private static final int GAP_TICKS = 40;            // zwischen zwei Nachrichten, egal an wen
    private static final int OFFLINE_TICKS = 1200;      // Freund nicht in der Spielerliste: nur jede Minute
    private static final int REFRESH_TICKS = 600;       // auch ohne Bewegung ab und zu ein Lebenszeichen
    private static final double MIN_MOVE = 5.0;

    public static Config config;
    /** Letzte bekannte Position je Freund. */
    public static final Map<String, Seen> SEEN = new LinkedHashMap<>();

    private static final Map<String, Sent> SENT = new HashMap<>();
    private static long ticks;
    private static long lastMessage;

    public record Seen(Waypoint waypoint, long time) { }

    private record Sent(Waypoint waypoint, long tick) { }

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
            for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
                if (!isFriend(player)) continue;
                String name = config.match(player.getGameProfile().name());
                SEEN.put(name, new Seen(new Waypoint(name, player.getBlockX(), player.getBlockY(),
                        player.getBlockZ(), world(client)), System.currentTimeMillis()));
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
            lastMessage = ticks + 60; // nach dem Beitreten kurz warten
        });
        HudElementRegistry.addLast(Identifier.of("freundwaypoint", "marker"), Marker::render);
    }

    public static boolean isFriend(Entity entity) {
        return config != null && entity instanceof PlayerEntity player
                && entity != MinecraftClient.getInstance().player
                && config.match(player.getGameProfile().name()) != null;
    }

    static AbstractClientPlayerEntity findPlayer(MinecraftClient client, String name) {
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (player != client.player && player.getGameProfile().name().equalsIgnoreCase(name)) return player;
        }
        return null;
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
                client.player.getBlockY(), client.player.getBlockZ(), world(client));
        String next = null;
        long oldest = Long.MAX_VALUE;
        for (String friend : config.friends) {
            // Sieht man sich gegenseitig, schickt der Server die Position schon selbst
            if (findPlayer(client, friend) != null) continue;
            Sent sent = SENT.get(friend);
            long at = sent == null ? Long.MIN_VALUE : sent.tick();
            if (sent != null) {
                long age = ticks - at;
                boolean online = client.player.networkHandler.getPlayerListEntry(friend) != null;
                if (age < (online ? SEND_TICKS : OFFLINE_TICKS)) continue;
                if (age < REFRESH_TICKS && !moved(sent.waypoint(), here)) continue;
            }
            if (next == null || at < oldest) { // wer am längsten wartet, ist dran
                next = friend;
                oldest = at;
            }
        }
        if (next == null) return;
        SENT.put(next, new Sent(here, ticks));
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
        if (name == null) return false; // nur von eingetragenen Freunden
        if (!SEEN.containsKey(name)) info(client, "§c" + name + " ist jetzt markiert");
        SEEN.put(name, new Seen(waypoint, System.currentTimeMillis()));
        return true;
    }

    private static void info(MinecraftClient client, String text) {
        if (client.player != null) client.player.sendMessage(Text.literal(text), true);
    }
}
