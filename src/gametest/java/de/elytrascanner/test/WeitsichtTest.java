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
            world.getServer().runCommand("fill -12 250 -12 12 250 12 minecraft:air");
            world.getServer().runCommand("tp @a 0 -58 0 0 -90");
            context.waitTicks(60);
            for (int height : new int[]{100, 300, 700}) for (boolean on : new boolean[]{false, true}) {
                boolean render = context.computeOnClient(c -> {
                    c.options.getViewDistance().setValue(10); c.options.getFov().setValue(30); c.options.hudHidden = true;
                    ElytraScannerClient.config.viewChunks = 100; ElytraScannerClient.config.viewEnabled = on;
                    c.worldRenderer.scheduleTerrainUpdate();
                    var p = new net.minecraft.client.network.OtherClientPlayerEntity(c.world, new com.mojang.authlib.GameProfile(new java.util.UUID(1, 2), "Freund"));
                    p.setId(4711);
                    p.refreshPositionAndAngles(0, height, 0, 0, 0);
                    c.world.addEntity(p);
                    return p.shouldRender(c.player.squaredDistanceTo(p));
                });
                System.out.println("SPIELER hoehe=" + height + " an=" + on + " zeichnen=" + render);
                context.waitTicks(40);
                context.takeScreenshot("p" + height + (on ? "_an" : "_aus"));
                context.runOnClient(c -> c.world.removeEntity(4711, net.minecraft.entity.Entity.RemovalReason.DISCARDED));
            }
        }
    }
}
