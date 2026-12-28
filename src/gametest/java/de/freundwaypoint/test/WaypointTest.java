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
            context.waitTicks(5);
            check(context.computeOnClient(c -> c.currentScreen != null && !FreundWaypoint.config.sharing), "0 ohne Code oeffnet Menue");
            context.takeScreenshot("menu");
            click(context, "code");
            String code = context.computeOnClient(c -> FreundWaypoint.config.code);
            check(code.matches("[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}") && context.computeOnClient(c -> c.keyboard.getClipboard()).equals(code), "Code erstellt und kopiert");
            click(context, "toggle-share");
            click(context, "done");
            check(context.computeOnClient(c -> FreundWaypoint.config.sharing), "Teilen an");
            List<String> beiStormy = new CopyOnWriteArrayList<>(), fremderCode = new CopyOnWriteArrayList<>();
            var stormy = new de.freundwaypoint.Relay(code.replace("-", ""), beiStormy::add);
            var fremder = new de.freundwaypoint.Relay("ABCDEFGH2345", fremderCode::add);
            for (int i = 0; i < 40 && beiStormy.isEmpty(); i++) context.waitTicks(20);
            beiStormy.clear();
            context.waitTicks(200);
            int anzahl = beiStormy.size();
            check(anzahl >= 8, "Freund bekommt jede Sekunde meine Position: " + anzahl + " in 10 s (zwei Wege) " + (anzahl > 0 ? beiStormy.get(0) : ""));
            check(fremderCode.isEmpty() && sent.isEmpty(), "falscher Code sieht nichts, keine /msg");
            String me = context.computeOnClient(c -> c.getSession().getUsername());

            // Freund meldet sich, heisst auf dem Server anders
            context.runOnClient(c -> {
                for (int id : new int[]{9100, 9101}) {
                    var p = new net.minecraft.client.network.OtherClientPlayerEntity(c.world, new com.mojang.authlib.GameProfile(new java.util.UUID(2, id), id == 9100 ? "KingNick" : "Gegner"));
                    p.setId(id);
                    p.refreshPositionAndAngles(id == 9100 ? 3 : -3, 0, 14, 0, 0);
                    c.world.addEntity(p);
                }
            });
            stormy.send("EchterName 3 0 14 minecraft:overworld 9100 " + System.currentTimeMillis() + " -");
            context.waitTicks(60);
            check(context.computeOnClient(c -> "EchterName".equals(FreundWaypoint.request) && FreundWaypoint.SEEN.isEmpty()), "Unbekannter: erst nachfragen");
            context.getInput().pressKey(45);
            context.waitTicks(5);
            context.takeScreenshot("menu_anfrage");
            click(context, "accept");
            click(context, "settings");
            context.takeScreenshot("neu_code");
            click(context, "done");
            stormy.send("EchterName 3 0 14 minecraft:overworld 9100 " + System.currentTimeMillis() + " -");
            context.waitTicks(60);
            check(context.computeOnClient(c -> c.hasOutline(c.world.getEntityById(9100)) && !c.hasOutline(c.world.getEntityById(9101))), "Nickname erkannt, Gegner leuchtet nicht");
            context.takeScreenshot("nick");
            context.runOnClient(c -> { for (int id : new int[]{9100, 9101}) c.world.removeEntity(id, net.minecraft.entity.Entity.RemovalReason.DISCARDED); });
            for (int i = 0; i < 6; i++) { stormy.send("EchterName " + (300 + i * 30) + " 90 1450 minecraft:overworld 9100 " + System.currentTimeMillis() + " -"); context.waitTicks(20); }
            check(context.computeOnClient(c -> at("EchterName").x() >= 420), "weit weg jede Sekunde neu");
            context.runOnClient(c -> FreundWaypoint.config.size = 20);
            context.waitTicks(2);
            context.takeScreenshot("klein");
            context.runOnClient(c -> FreundWaypoint.config.size = 100);
            stormy.send("EchterName 9000 90 6000 minecraft:overworld 9100 " + System.currentTimeMillis() + " -");
            context.waitTicks(60);
            check(context.computeOnClient(c -> at("EchterName") == null), "ab 10000 geloescht");
            stormy.send("EchterName 100 90 200 minecraft:overworld 9100 " + System.currentTimeMillis() + " anderer.net");
            context.waitTicks(40);
            check(context.computeOnClient(c -> at("EchterName") == null), "anderer Server ignoriert");
            stormy.send("EchterName 1 70 2 minecraft:the_nether 9100 " + System.currentTimeMillis() + " -");
            context.waitTicks(40);
            context.takeScreenshot("nether");
            stormy.close();
            fremder.close();
            server.runCommand("tellraw @a \"[Alt -> dir] [WP] AlterFreund 5 5 5 minecraft:overworld 12\"");
            context.waitTicks(10);
            context.takeScreenshot("chat_leer");
            context.getInput().pressKey(48);
            check(context.computeOnClient(c -> !de.freundwaypoint.Config.load().sharing), "Einstellung gespeichert");
            context.runOnClient(c -> FreundWaypoint.SEEN.clear());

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
            check(context.computeOnClient(c -> FreundWaypoint.config.size) == 160, "Groesse einstellen");
            context.takeScreenshot("neu_einstellungen");
            context.runOnClient(c -> { FreundWaypoint.config.style("Kumpel1").glowColor = 0xBF5AF2; FreundWaypoint.config.style("Stormy2").waypointColor = 0xFF9F0A; });
            click(context, "done");
            context.waitTicks(3);
            context.takeScreenshot("arten");
            check(context.computeOnClient(c -> c.currentScreen == null && c.hasOutline(c.world.getEntityById(9000)) && c.world.getEntityById(9000).getTeamColorValue() == 0xBF5AF2
                    && !c.hasOutline(c.world.getEntityById(9002))), "eigene Farben, nur Leuchten und nur Waypoint");
            check(context.computeOnClient(c -> { var l = de.freundwaypoint.Config.load(); return l.size == 160 && l.style("Kumpel1").glowColor == 0xBF5AF2 && !l.style("Kumpel1").waypoint; }), "Aussehen gespeichert");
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
            check(sent.isEmpty(), "nie eine /msg geschickt");
        }
    }
}
