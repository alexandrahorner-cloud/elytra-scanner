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
            for (int clouds : new int[]{128, 2}) for (int chunks : new int[]{32, 70, 100}) {
                context.runOnClient(c -> { c.options.getViewDistance().setValue(10); c.options.getCloudRenderDistance().setValue(clouds); c.options.hudHidden = true;
                    ElytraScannerClient.config.viewChunks = chunks; ElytraScannerClient.config.viewEnabled = true; c.worldRenderer.scheduleTerrainUpdate(); });
                world.getServer().runCommand("tp @a 0 1000 0 0 90");
                context.waitTicks(120);
                context.takeScreenshot("w" + clouds + "_c" + chunks);
            }
        }
    }
}
