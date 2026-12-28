package de.elytrascanner.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.elytrascanner.Weitsicht;
import net.minecraft.client.render.ChunkRenderingDataPreparer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Minecraft zeichnet nach oben und unten nur so viele Chunks, wie die Render Distance groß ist.
 * Hier wird nur dieser Höhenvergleich erweitert, zur Seite bleibt alles gleich.
 */
@Mixin(ChunkRenderingDataPreparer.class)
public class ChunkRenderingDataPreparerMixin {
    @ModifyExpressionValue(
            method = "getRenderedChunk(JLnet/minecraft/client/render/chunk/ChunkBuilder$BuiltChunk;Lnet/minecraft/util/math/Direction;)Lnet/minecraft/client/render/chunk/ChunkBuilder$BuiltChunk;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/BuiltChunkStorage;getViewDistance()I"))
    private int queuebot$verticalDistance(int distance) {
        return Math.max(distance, Weitsicht.chunks());
    }
}
