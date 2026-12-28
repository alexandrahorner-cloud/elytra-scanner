package de.freundwaypoint.test;

import de.freundwaypoint.FreundWaypoint;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class WaypointTest implements FabricClientGameTest {
    private static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
    }

    /** Klickt im Menü auf eine Fläche. */
    private static void click(ClientGameTestContext context, String id) {
        double[] p = context.computeOnClient(c -> {
            double[] m = ((de.freundwaypoint.MenuScreen) c.currentScreen).center(id);
            double f = c.getWindow().getScaleFactor();
            return new double[]{m[0] * f, m[1] * f};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTick();
        context.getInput().pressMouse(0);
        context.waitTicks(8);
    }

    private static de.freundwaypoint.Waypoint at(String name) {
        var seen = FreundWaypoint.SEEN.get(name);
        return seen == null ? null : seen.waypoint();
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        List<String> sent = new CopyOnWriteArrayList<>();
        ClientSendMessageEvents.COMMAND.register(sent::add);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            var server = world.getServer();
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a 0 0 0 0 0");
            context.waitTicks(10);

            context.getInput().pressKey(48);
            context.waitTicks(3);
            check(context.computeOnClient(c -> c.currentScreen != null) && sent.isEmpty(), "0 ohne Namen oeffnet Menue");
            context.takeScreenshot("menu");
            String me = context.computeOnClient(c -> { c.currentScreen.close(); FreundWaypoint.config.setFriends(c.getSession().getUsername()); return FreundWaypoint.config.friends.get(0); });
            context.waitTicks(150);
            check(sent.isEmpty(), "aus: nichts gesendet");
            context.getInput().pressKey(48);
            context.waitTicks(20);
            check(sent.size() == 1 && sent.get(0).matches("msg " + me + " \\[WP] " + me + " 0 0 0 minecraft:overworld \\d+"), "0 an: sendet " + sent);
            check(context.computeOnClient(c -> FreundWaypoint.SEEN.isEmpty()), "eigenes Echo ignoriert");
            context.takeScreenshot("chat_leer");
            context.waitTicks(230);
            check(sent.size() == 1, "ohne Bewegung: nicht nochmal");
            for (int i = 1; i <= 10; i++) { server.runCommand("tp @a " + i * 60 + " 0 0 0 0"); context.waitTicks(40); }
            int bis = sent.size();
            for (int i = 1; i <= 40; i++) { server.runCommand("tp @a " + (600 + i * 15) + " 0 0 0 0"); context.waitTicks(5); }
            int schnell = sent.size() - bis;
            check(schnell >= 8 && schnell <= 11, "jede Sekunde: " + schnell + " Nachrichten in 10 s");
            context.runOnClient(c -> FreundWaypoint.config.interval = 5);
            for (int i = 1; i <= 40; i++) { server.runCommand("tp @a " + (1200 + i * 15) + " 0 0 0 0"); context.waitTicks(5); }
            int langsam = sent.size() - bis - schnell;
            check(langsam >= 1 && langsam <= 3, "Regler 5 s: " + langsam + " Nachrichten in 10 s");
            context.runOnClient(c -> FreundWaypoint.config.interval = 1);
            context.runOnClient(c -> FreundWaypoint.config.setFriends("Offline1"));
            int before = sent.size();
            for (int i = 1; i <= 6; i++) { server.runCommand("tp @a " + i * 60 + " 0 0 0 0"); context.waitTicks(50); }
            check(sent.size() <= before + 1, "Freund offline: kein Spam");
            context.getInput().pressKey(48);
            check(context.computeOnClient(c -> !de.freundwaypoint.Config.load().sharing), "Einstellung gespeichert");
            server.runCommand("tp @a 0 0 0 0 0");
            context.waitTicks(20);

            context.runOnClient(c -> FreundWaypoint.config.setFriends("Kumpel1, Stormy2 ; kumpel1,x"));
            server.runCommand("fill -4 -2 14 1 3 14 minecraft:stone");
            context.runOnClient(c -> {
                int id = 9000;
                for (String name : new String[]{"Kumpel1", "Gegner", "Stormy2"}) {
                    var p = new net.minecraft.client.network.OtherClientPlayerEntity(c.world, new com.mojang.authlib.GameProfile(new java.util.UUID(1, id), name));
                    p.setId(id);
                    p.refreshPositionAndAngles(name.equals("Gegner") ? 4 : name.equals("Stormy2") ? -9 : -2, 0, name.equals("Gegner") ? 12 : 20, 0, 0);
                    c.world.addEntity(p);
                    id++;
                }
            });
            context.waitTicks(15);
            check(context.computeOnClient(c -> c.hasOutline(c.world.getEntityById(9000)) && !c.hasOutline(c.world.getEntityById(9001)) && c.hasOutline(c.world.getEntityById(9002)) && FreundWaypoint.config.friends.size() == 2
                    && c.world.getEntityById(9000).getTeamColorValue() == 0xFFFFFF), "beide Freunde leuchten weiss, Gegner nicht");
            context.takeScreenshot("leuchtet");
            context.getInput().pressKey(45);
            context.waitTicks(3);
            click(context, "field-name");
            context.getInput().typeChars("Dritter3");
            context.waitTicks(3);
            click(context, "add");
            check(context.computeOnClient(c -> FreundWaypoint.config.friends.toString().equals("[Kumpel1, Stormy2, Dritter3]")), "Name im Menue eintragen");
            click(context, "friend0");
            context.takeScreenshot("neu_freund");
            click(context, "toggle-waypoint");
            click(context, "color-glow");
            context.takeScreenshot("neu_raster");
            click(context, "colors");
            int raster = context.computeOnClient(c -> FreundWaypoint.config.style("Kumpel1").glowColor);
            click(context, "spectrum");
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            context.takeScreenshot("neu_spektrum");
            click(context, "colors");
            int spektrum = context.computeOnClient(c -> FreundWaypoint.config.style("Kumpel1").glowColor);
            check(raster != 0xFFFFFF && spektrum != raster, "Farbe waehlen: " + Integer.toHexString(raster) + " " + Integer.toHexString(spektrum));
            click(context, "back");
            click(context, "friend1");
            click(context, "toggle-glow");
            click(context, "settings");
            click(context, "size");
            check(context.computeOnClient(c -> FreundWaypoint.config.size) == 180, "Groesse einstellen");
            context.takeScreenshot("neu_einstellungen");
            context.runOnClient(c -> { FreundWaypoint.config.style("Kumpel1").glowColor = 0xBF5AF2; FreundWaypoint.config.style("Stormy2").waypointColor = 0xFF9F0A; });
            click(context, "done");
            context.waitTicks(3);
            context.takeScreenshot("arten");
            check(context.computeOnClient(c -> c.currentScreen == null && c.hasOutline(c.world.getEntityById(9000)) && c.world.getEntityById(9000).getTeamColorValue() == 0xBF5AF2
                    && !c.hasOutline(c.world.getEntityById(9002))), "eigene Farben, nur Leuchten und nur Waypoint");
            check(context.computeOnClient(c -> { var l = de.freundwaypoint.Config.load(); return l.size == 180 && l.style("Kumpel1").glowColor == 0xBF5AF2 && !l.style("Kumpel1").waypoint; }), "Aussehen gespeichert");
            context.runOnClient(c -> FreundWaypoint.config.style("Kumpel1").waypoint = true);
            context.runOnClient(c -> c.world.getEntityById(9000).refreshPositionAndAngles(3, 3, 25, 0, 0));
            context.waitTicks(3);
            context.takeScreenshot("gelaufen");
            check(context.computeOnClient(c -> at("Kumpel1").x() == 3 && at("Kumpel1").z() == 25), "Markierung laeuft mit");
            context.runOnClient(c -> { c.world.removeEntity(9000, net.minecraft.entity.Entity.RemovalReason.DISCARDED); c.world.removeEntity(9001, net.minecraft.entity.Entity.RemovalReason.DISCARDED); c.world.removeEntity(9002, net.minecraft.entity.Entity.RemovalReason.DISCARDED); });
            context.waitTicks(3);
            context.takeScreenshot("zuletzt");
            context.runOnClient(c -> FreundWaypoint.SEEN.clear());
            server.runCommand("fill -4 -2 14 1 3 14 minecraft:air");
            server.runCommand("tellraw @a \"[Fremder -> dir] [WP] Fremder 5 5 5 minecraft:overworld\"");
            context.waitTicks(5);
            check(context.computeOnClient(c -> FreundWaypoint.SEEN.isEmpty()), "Fremder ignoriert");
            server.runCommand("fill 39 10 60 41 12 62 minecraft:gold_block");
            server.runCommand("tellraw @a [{\"text\":\"[Kumpel1 -> dir] \",\"color\":\"red\"},\"[WP] kumpel1 40 10 61 minecraft:overworld\"]");
            context.waitTicks(10);
            check(context.computeOnClient(c -> at("Kumpel1") != null && at("Kumpel1").x() == 40), "Freund kommt an");
            context.takeScreenshot("vorne");
            server.runCommand("tp @a 0 40 0 -60 30"); context.waitTicks(20); context.takeScreenshot("von_oben");
            server.runCommand("tp @a 0 0 0 180 0"); context.waitTicks(20); context.takeScreenshot("hinten");
            server.runCommand("tellraw @a \"[WP] Kumpel1 200 150 500 minecraft:overworld\"");
            server.runCommand("tellraw @a \"[WP] Stormy2 -100 60 1500 minecraft:overworld\"");
            server.runCommand("tp @a 0 0 0 -5 -8"); context.waitTicks(50); context.takeScreenshot("m550");
            server.runCommand("msg @a [WP] Kumpel1 -3000 90 4000 minecraft:overworld");
            server.runCommand("tp @a 0 0 0 40 0"); context.waitTicks(20);
            check(context.computeOnClient(c -> at("Kumpel1").x() == -3000), "neuer ersetzt alten, per /msg");
            context.takeScreenshot("weit");
            server.runCommand("tellraw @a \"[WP] Kumpel1 1 70 2 minecraft:the_nether\""); context.waitTicks(10);
            context.takeScreenshot("nether");
            context.runOnClient(c -> FreundWaypoint.SEEN.clear());
            server.runCommand("tellraw @a \"[WP] Kumpel1 0 70 1400 minecraft:overworld\"");
            context.waitTicks(20);
            server.runCommand("tellraw @a \"[WP] Kumpel1 40 70 1400 minecraft:overworld\"");
            context.waitTicks(3);
            double x1 = context.computeOnClient(c -> FreundWaypoint.SEEN.get("Kumpel1").position().x);
            context.waitTicks(6);
            double x2 = context.computeOnClient(c -> FreundWaypoint.SEEN.get("Kumpel1").position().x);
            context.waitTicks(40);
            double x3 = context.computeOnClient(c -> FreundWaypoint.SEEN.get("Kumpel1").position().x);
            check(x1 < x2 && x2 < x3 && x3 == 40.5, "gleitet statt springt: " + x1 + " " + x2 + " " + x3);
            // Anfrage von einem Unbekannten, der auf dem Server anders heisst
            context.runOnClient(c -> { FreundWaypoint.SEEN.clear(); FreundWaypoint.config.setFriends(""); FreundWaypoint.request = null; });
            server.runCommand("tp @a 0 0 0 0 0");
            context.waitTicks(10);
            context.runOnClient(c -> {
                for (int id : new int[]{9100, 9101}) {
                    var p = new net.minecraft.client.network.OtherClientPlayerEntity(c.world, new com.mojang.authlib.GameProfile(new java.util.UUID(2, id), id == 9100 ? "KingNick" : "Gegner"));
                    p.setId(id);
                    p.refreshPositionAndAngles(id == 9100 ? 3 : -3, 0, 14, 0, 0);
                    c.world.addEntity(p);
                }
            });
            server.runCommand("tellraw @a \"[WP] EchterName 3 0 14 minecraft:overworld 9100\"");
            context.waitTicks(5);
            check(context.computeOnClient(c -> "EchterName".equals(FreundWaypoint.request) && FreundWaypoint.SEEN.isEmpty() && !c.hasOutline(c.world.getEntityById(9100))), "Unbekannter: erst nachfragen");
            context.takeScreenshot("anfrage");
            int vorher = sent.size();
            context.getInput().pressKey(45);
            context.waitTicks(5);
            context.takeScreenshot("menu_anfrage");
            click(context, "accept");
            context.runOnClient(c -> c.currentScreen.close());
            context.waitTicks(5);
            server.runCommand("tellraw @a \"[WP] EchterName 3 0 14 minecraft:overworld 9100\"");
            context.waitTicks(70);
            check(context.computeOnClient(c -> c.hasOutline(c.world.getEntityById(9100)) && !c.hasOutline(c.world.getEntityById(9101))), "Nickname erkannt, Gegner leuchtet nicht");
            check(sent.size() > vorher && sent.get(vorher).startsWith("msg EchterName [WP] "), "schickt eigenen Standort zurueck");
            int nah = sent.size();
            context.takeScreenshot("nick");
            for (int i = 1; i <= 6; i++) { server.runCommand("tp @a 0 0 " + -i * 8 + " 0 0"); context.waitTicks(50); }
            check(sent.size() - nah <= 2, "in der Naehe kaum Nachrichten: " + (sent.size() - nah));
            context.runOnClient(c -> { for (int id : new int[]{9100, 9101}) c.world.removeEntity(id, net.minecraft.entity.Entity.RemovalReason.DISCARDED); FreundWaypoint.config.sharing = false; });
            // zwei entfernte Freunde: beide bekommen Nachrichten, mit Abstand
            context.runOnClient(c -> FreundWaypoint.config.setFriends("Weg1,Weg2"));
            int start = sent.size();
            context.getInput().pressKey(48);
            context.waitTicks(10);
            int first = sent.size() - start;
            context.waitTicks(60);
            check(first == 1 && sent.size() - start == 2 && sent.get(start).startsWith("msg Weg1 ") && sent.get(start + 1).startsWith("msg Weg2 "), "zwei Freunde nacheinander");
        }
    }
}
