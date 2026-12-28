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

/** Lässt den eingetragenen Freund rot leuchten und zeigt eine Markierung, die live mitläuft. */
public final class FreundWaypoint implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("FreundWaypoint");
    private static final int KEY_0 = 48;
    private static final int KEY_SZ = 45; // ß auf deutscher Tastatur

    private static final int SEND_TICKS = 100;          // alle 5 Sekunden, öfter wäre Spam
    private static final int OFFLINE_TICKS = 1200;      // Freund nicht in der Spielerliste: nur jede Minute
    private static final int REFRESH_TICKS = 600;       // auch ohne Bewegung ab und zu ein Lebenszeichen
    private static final double MIN_MOVE = 5.0;

    public static Config config;
    public static Waypoint received;
    public static long receivedAt;

    private static int sinceSent;
    private static Waypoint lastSent;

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
            // Position merken, damit die Markierung bleibt, wenn der Server ihn nicht mehr schickt
            AbstractClientPlayerEntity friend = findFriend(client);
            if (friend != null) received = new Waypoint(config.friend, friend.getBlockX(), friend.getBlockY(),
                    friend.getBlockZ(), world(client));
            if (friend != null) receivedAt = System.currentTimeMillis();
            while (share.wasPressed()) toggle(client);
            while (menu.wasPressed()) client.setScreen(new MenuScreen());
            // Sieht man sich gegenseitig, schickt der Server die Position schon selbst
            sinceSent++;
            if (config.sharing && !config.friend.isBlank() && friend == null) tick(client);
        });

        // Die Nachrichten der Mod werden gelesen und aus dem Chat ausgeblendet
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !handle(message));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> !handle(message));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            received = null;
            lastSent = null;
            sinceSent = 0;
        });
        HudElementRegistry.addLast(Identifier.of("freundwaypoint", "marker"), Marker::render);
    }

    public static boolean isFriend(Entity entity) {
        return config != null && !config.friend.isBlank() && entity instanceof PlayerEntity player
                && entity != MinecraftClient.getInstance().player
                && player.getGameProfile().name().equalsIgnoreCase(config.friend);
    }

    static AbstractClientPlayerEntity findFriend(MinecraftClient client) {
        if (client.world == null || config.friend.isBlank()) return null;
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (isFriend(player)) return player;
        }
        return null;
    }

    static void toggle(MinecraftClient client) {
        if (!config.sharing && config.friend.isBlank()) {
            client.setScreen(new MenuScreen());
            return;
        }
        config.sharing = !config.sharing;
        config.save(); // bleibt auch nach einem Neustart so
        if (config.sharing) lastSent = null;
        info(client, "Standort für " + config.friend + ": " + (config.sharing ? "§aAN" : "§cAUS"));
    }

    private static void tick(MinecraftClient client) {
        boolean online = client.player.networkHandler.getPlayerListEntry(config.friend) != null;
        if (sinceSent < (online ? SEND_TICKS : OFFLINE_TICKS)) return;
        if (lastSent != null && !moved(client) && sinceSent < REFRESH_TICKS) return;
        lastSent = new Waypoint(client.getSession().getUsername(), client.player.getBlockX(),
                client.player.getBlockY(), client.player.getBlockZ(), world(client));
        sinceSent = 0;
        client.player.networkHandler.sendChatCommand(config.line(lastSent.text()));
    }

    private static boolean moved(MinecraftClient client) {
        return !lastSent.world().equals(world(client))
                || client.player.squaredDistanceTo(lastSent.x() + 0.5, lastSent.y(), lastSent.z() + 0.5) > MIN_MOVE * MIN_MOVE;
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
        if (!waypoint.name().equalsIgnoreCase(config.friend.trim())) return false;            // nur vom eigenen Freund
        if (received == null) info(client, "§c" + waypoint.name() + " ist jetzt markiert");
        received = waypoint;
        receivedAt = System.currentTimeMillis();
        return true;
    }

    private static void info(MinecraftClient client, String text) {
        if (client.player != null) client.player.sendMessage(Text.literal(text), true);
    }
}
