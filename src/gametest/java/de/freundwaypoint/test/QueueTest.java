package de.freundwaypoint.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.lang.management.ManagementFactory;

public class QueueTest implements FabricClientGameTest {
    private static void measure(ClientGameTestContext context, String what) {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            System.gc();
            context.waitTicks(10);
            best = Math.min(best, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
        }
        long rss = 0;
        String nmt = "";
        try {
            for (String l : java.nio.file.Files.readAllLines(java.nio.file.Path.of("/proc/self/status"))) if (l.startsWith("VmRSS")) rss = Long.parseLong(l.replaceAll("\\D", "")) / 1024;
            var p = new ProcessBuilder(System.getProperty("java.home") + "/bin/jcmd", "" + ProcessHandle.current().pid(), "GC.class_histogram").start();
            String[] lines = new String(p.getInputStream().readAllBytes()).split("\n");
            StringBuilder b = new StringBuilder();
            for (String l : lines) if (l.matches(".*(freundwaypoint|elytrascanner|class_377|FontStorage|TrueTypeFont|BakedGlyph|NativeImage|ItemStack |Int2ObjectOpenHashMap|Int2IntOpen|CodePointMap|GlyphContainer).*") || l.matches("\\s+([1-9]|1[0-9]):.*")) b.append("HIST ").append(what).append(' ').append(l.trim()).append('\n');
            nmt = b.toString();
        } catch (Exception e) {
            nmt = e.toString();
        }
        System.out.println("MESSUNG " + what + ": heap " + best / 1024 + " KB, prozess " + rss + " MB, threads " + Thread.activeCount());
        System.out.println(nmt);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        measure(context, "titel");
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            world.getServer().runCommand("gamerule doMobSpawning false");
            world.getServer().runCommand("kill @e[type=!player]");
            context.waitTicks(200);
            measure(context, "welt");
            if (System.getenv("OHNE") != null) return;
            context.runOnClient(c -> { de.freundwaypoint.FreundWaypoint.config.code = "ABCDEFGH2345"; de.freundwaypoint.FreundWaypoint.config.sharing = true; });
            context.getInput().pressKey(85);
            for (String page : new String[]{"nav-items", "nav-discord", "nav-view", "nav-friends", "nav-settings"}) {
                context.waitTicks(10);
                double[] p = context.computeOnClient(c -> { double[] m = ((de.freundwaypoint.MenuScreen) c.currentScreen).center(page); double f = c.getWindow().getScaleFactor(); return new double[]{m[0] * f, m[1] * f}; });
                context.getInput().setCursorPos(p[0], p[1]);
                context.waitTick();
                context.getInput().pressMouse(0);
            }
            context.waitTicks(10);
            measure(context, "menue");
            context.runOnClient(c -> c.currentScreen.close());
            context.waitTicks(200);
            measure(context, "danach");
        }
    }
}
