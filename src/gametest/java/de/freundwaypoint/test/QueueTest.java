package de.freundwaypoint.test;

import de.elytrascanner.ElytraScannerClient;
import de.freundwaypoint.FreundWaypoint;
import de.freundwaypoint.MenuScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class QueueTest implements FabricClientGameTest {
    private static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
    }

    private static void click(ClientGameTestContext context, String id) {
        double[] p = context.computeOnClient(c -> {
            double[] m = ((MenuScreen) c.currentScreen).center(id);
            if (m == null) throw new AssertionError("Fläche fehlt: " + id);
            double f = c.getWindow().getScaleFactor();
            return new double[]{m[0] * f, m[1] * f};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTick();
        context.getInput().pressMouse(0);
        context.waitTicks(8);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        List<String> sent = new CopyOnWriteArrayList<>();
        ClientSendMessageEvents.COMMAND.register(sent::add);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            MixinEnvironment.getCurrentEnvironment().audit();
            world.getServer().runCommand("gamemode spectator @a");
            context.waitTicks(10);
            context.getInput().pressKey(85);
            context.waitTicks(10);
            context.takeScreenshot("bot");
            click(context, "mode1");
            click(context, "field-target");
            context.getInput().typeChars("Gegner_1");
            click(context, "pause");
            context.takeScreenshot("bot_duell");

            click(context, "nav-items");
            click(context, "field-search");
            context.getInput().typeChars("totem");
            context.waitTicks(3);
            click(context, "item-minecraft:totem_of_undying");
            click(context, "more");
            click(context, "more");
            context.takeScreenshot("items_suche");
            check(context.computeOnClient(c -> ElytraScannerClient.config.wanted.toString()).equals("{minecraft:elytra=1, minecraft:totem_of_undying=3}"), "Item mit Anzahl gewaehlt");
            click(context, "field-count");
            context.getInput().pressKey(259);
            context.getInput().typeChars("6");
            context.waitTicks(2);
            check(context.computeOnClient(c -> ElytraScannerClient.config.wanted.get("minecraft:totem_of_undying")) == 16, "Anzahl getippt");
            click(context, "field-search");
            for (int i = 0; i < 5; i++) context.getInput().pressKey(259);
            context.waitTicks(3);
            click(context, "item-minecraft:stone");
            context.getInput().scroll(-3);
            context.waitTicks(3);
            context.takeScreenshot("items");
            click(context, "drop");
            check(context.computeOnClient(c -> !ElytraScannerClient.config.wanted.containsKey("minecraft:stone")), "Item entfernt");

            click(context, "nav-discord");
            context.runOnClient(c -> c.keyboard.setClipboard("quatsch"));
            click(context, "toggle-channel1");
            click(context, "link0");
            context.takeScreenshot("discord");
            click(context, "nav-view");
            click(context, "sight");
            context.runOnClient(c -> c.options.getViewDistance().setValue(16));
            click(context, "save-ram");
            context.takeScreenshot("sicht");
            check(context.computeOnClient(c -> c.options.getViewDistance().getValue()) == 8, "RAM sparen");
            check(context.computeOnClient(c -> ElytraScannerClient.config.viewBlocks) == 550, "Weitsicht");

            click(context, "nav-friends");
            click(context, "field-name");
            context.getInput().typeChars("Stormy2");
            context.waitTicks(2);
            click(context, "add");
            context.takeScreenshot("freund");
            click(context, "color-waypoint");
            click(context, "colors");
            context.takeScreenshot("farbe");
            click(context, "back");
            click(context, "friends-back");
            context.runOnClient(c -> FreundWaypoint.request = "Dritter3");
            context.waitTicks(3);
            context.takeScreenshot("freunde");
            click(context, "nav-settings");
            click(context, "code");
            click(context, "toggle-share");
            context.takeScreenshot("waypoints");
            click(context, "done");
            check(context.computeOnClient(c -> c.currentScreen == null && FreundWaypoint.config.sharing && FreundWaypoint.config.friends.contains("Stormy2")), "Freund eingetragen, Teilen an");
            context.getInput().pressKey(45);
            context.waitTicks(5);
            check(context.computeOnClient(c -> c.currentScreen instanceof MenuScreen), "ß oeffnet dasselbe Fenster");
            click(context, "nav-bot");
            click(context, "start");
            context.waitTicks(30);
            check(context.computeOnClient(c -> c.currentScreen == null) && sent.contains("rtpqueue"), "Bot startet " + sent);
            context.getInput().pressKey(85);
            context.waitTicks(5);
            check(context.computeOnClient(c -> c.currentScreen == null), "U stoppt den Bot");
            context.getInput().pressKey(85);
            context.waitTicks(5);
            check(context.computeOnClient(c -> c.currentScreen instanceof MenuScreen), "U oeffnet das Menue wieder");
        }
    }
}
