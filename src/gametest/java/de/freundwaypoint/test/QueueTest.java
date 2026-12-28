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
            context.runOnClient(c -> { ElytraScannerClient.config.wanted.clear(); ElytraScannerClient.config.wanted.put("minecraft:elytra", 1); ElytraScannerClient.config.wanted.put("minecraft:totem_of_undying", 2); });
            for (int i = 0; i < 8; i++) { click(context, "field-target"); context.getInput().pressKey(259); }
            context.takeScreenshot("bot_rtp");
            List<String> names = List.of("Nix_1", "NurEly", "WenigTotem", "Passt_1", "Nix_1");
            FakeQueue.reset(names);
            click(context, "start");
            for (int i = 0; i < 120 && FakeQueue.fight == null; i++) context.waitTicks(20);
            check("Passt_1".equals(FakeQueue.fight), "RTP: tritt gegen den mit den Items an " + FakeQueue.log);
            int size = FakeQueue.log.size();
            context.waitTicks(200);
            check(FakeQueue.log.size() == size && context.computeOnClient(c -> c.currentScreen == null), "RTP: danach ist der Bot aus");

            // Server, bei dem man nach dem Fund nicht mehr ansteht: /rtpqueue wirkt dann andersherum
            FakeQueue.outAfterMatch = true;
            FakeQueue.reset(names);
            FakeQueue.findTicks = 40;
            start(context);
            for (int i = 0; i < 160 && FakeQueue.fight == null; i++) context.waitTicks(20);
            check("Passt_1".equals(FakeQueue.fight), "RTP: klappt auch, wenn /rtpqueue andersherum wirkt " + FakeQueue.log);
            FakeQueue.outAfterMatch = false;

            // lange kein Gegner: nicht aufgeben
            FakeQueue.reset(names.subList(3, 4));
            FakeQueue.findTicks = 900;
            start(context);
            for (int i = 0; i < 80 && FakeQueue.fight == null; i++) context.waitTicks(20);
            check("Passt_1".equals(FakeQueue.fight), "RTP: wartet auch laenger als 30 s " + FakeQueue.log);

            // nur gegen einen bestimmten Spieler
            FakeQueue.findTicks = 5;
            FakeQueue.reset(List.of("Passt_1", "Nix_1", "NurEly"));
            context.getInput().pressKey(85);
            context.waitTicks(5);
            click(context, "field-target");
            context.getInput().typeChars("nix_1");
            click(context, "start");
            for (int i = 0; i < 80 && FakeQueue.fight == null; i++) context.waitTicks(20);
            check("Nix_1".equals(FakeQueue.fight), "RTP: nur gegen einen Spieler " + FakeQueue.log);

            // Nur scannen: geht nie in den Kampf
            FakeQueue.reset(List.of("Passt_1", "NurEly"));
            context.getInput().pressKey(85);
            context.waitTicks(5);
            click(context, "mode0");
            click(context, "start");
            context.waitTicks(400);
            check(FakeQueue.fight == null && FakeQueue.log.contains("invsee NurEly"), "Nur scannen: kein Kampf " + FakeQueue.log);
            context.getInput().pressKey(85);
            context.waitTicks(5);
            context.runOnClient(c -> { if (c.currentScreen != null) c.setScreen(null); });
            context.waitTicks(100);
            context.getInput().pressKey(85);
            context.waitTicks(5);
            check(context.computeOnClient(c -> c.currentScreen instanceof MenuScreen), "U stoppt und oeffnet das Menue");
        }
    }

    private static void start(ClientGameTestContext context) {
        context.getInput().pressKey(85);
        context.waitTicks(5);
        click(context, "start");
    }
}
