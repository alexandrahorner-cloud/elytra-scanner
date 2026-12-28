package de.elytrascanner;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;

/** Entscheidet, ob man in einem gefundenen Match bleibt. */
final class Leave {
    /** RTP-Modus: suchen, bis ein passender Gegner kommt, und dann gegen ihn antreten. Sonst nur scannen. */
    static boolean hunt;
    /** Im RTP-Modus nur gegen diesen Spieler, leer = jeder mit den gewählten Items. */
    static String target = "";

    /** Match läuft, das Inventar ist noch nicht geprüft. */
    static boolean pending;
    /** Der gesuchte Spieler ist es. */
    static boolean locked;

    private Leave() { }

    /** Ein Gegner wurde gefunden: drinbleiben und prüfen oder sofort wieder raus. */
    static void now(String name) {
        locked = hunt && !target.isEmpty() && target.equalsIgnoreCase(name);
        pending = hunt && target.isEmpty();
        if (!locked && !pending) exit(MinecraftClient.getInstance());
    }

    static void reset() {
        locked = false;
        pending = false;
    }

    /** Doch nicht der Richtige: Match verlassen. */
    static void cancel(MinecraftClient client) {
        if (!pending) return;
        pending = false;
        exit(client);
    }

    private static void exit(MinecraftClient client) {
        if (client.player == null || client.player.networkHandler == null) return;
        if (client.currentScreen instanceof HandledScreen<?> && !(client.currentScreen instanceof InventoryScreen)
                && !(client.currentScreen instanceof CreativeInventoryScreen)) client.player.closeHandledScreen();
        client.player.networkHandler.sendChatCommand("rtpqueue");
        Pace.sent();
    }
}
