package de.elytrascanner.test;

import de.elytrascanner.ElytraScannerClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.spongepowered.asm.mixin.MixinEnvironment;

public class WeitsichtTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            MixinEnvironment.getCurrentEnvironment().audit();
            world.getServer().runCommand("gamemode spectator @a");
            world.getServer().runCommand("fill -12 318 -12 12 318 12 minecraft:gold_block");
            // Regler im echten Menü ganz links und ganz rechts anklicken
            for (int side : new int[]{0, 1}) {
                context.getInput().pressKey(85);
                context.waitTicks(5);
                double[] p = context.computeOnClient(c -> {
                    double s = c.getWindow().getScaleFactor();
                    return new double[]{(c.currentScreen.width / 2 - 154 + (side == 0 ? 2 : 147)) * s, 156 * s};
                });
                context.getInput().setCursorPos(p[0], p[1]);
                context.getInput().pressMouse(0);
                context.waitTicks(3);
                context.takeScreenshot("menu" + side);
                System.out.println("REGLER " + side + " = " + context.computeOnClient(c -> ElytraScannerClient.config.viewBlocks));
                context.runOnClient(c -> c.currentScreen.close());
            }
            for (int blocks : new int[]{100, 500, 1000}) {
                context.runOnClient(c -> { c.options.getViewDistance().setValue(10); c.options.getCloudRenderDistance().setValue(2); c.options.hudHidden = true;
                    ElytraScannerClient.config.viewBlocks = blocks; c.worldRenderer.scheduleTerrainUpdate(); });
                for (int up : new int[]{500, 1000}) {
                    world.getServer().runCommand("tp @a 0 " + (up - 60) + " 20 0 90");
                    context.waitTicks(100);
                    context.takeScreenshot("b" + blocks + "_h" + up);
                }
                world.getServer().runCommand("tp @a 0 -58 0 0 -90");
                context.waitTicks(100);
                context.takeScreenshot("b" + blocks + "_hoch");
            }
        }
    }
}
