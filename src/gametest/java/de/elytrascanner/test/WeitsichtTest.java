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
            world.getServer().runCommand("fill -12 250 -12 12 250 12 minecraft:gold_block");
            for (int distance : new int[]{6, 10}) {
                context.runOnClient(c -> { c.options.getViewDistance().setValue(distance); c.options.hudHidden = true; });
                for (boolean on : new boolean[]{false, true}) {
                    context.runOnClient(c -> { ElytraScannerClient.config.viewChunks = 32; ElytraScannerClient.config.viewEnabled = on; });
                    String suffix = "_rd" + distance + (on ? "_an" : "_aus");
                    world.getServer().runCommand("tp @a 40 240 40 0 90");
                    context.waitTicks(120);
                    context.takeScreenshot("runter" + suffix);
                    world.getServer().runCommand("tp @a 40 340 40 0 90");
                    context.waitTicks(60);
                    context.takeScreenshot("runter_ueber_welt" + suffix);
                    world.getServer().runCommand("tp @a 0 -58 0 0 -90");
                    context.waitTicks(60);
                    context.takeScreenshot("hoch" + suffix);
                }
            }
        }
    }
}
