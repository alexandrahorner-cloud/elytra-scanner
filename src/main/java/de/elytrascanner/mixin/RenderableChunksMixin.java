package de.elytrascanner.mixin;

import de.elytrascanner.Weitsicht;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Unter 8 Chunks Render Distance deckt der Suchbaum nicht die ganze Welthöhe ab. */
@Mixin(targets = "net.minecraft.client.render.ChunkRenderingDataPreparer$RenderableChunks")
public class RenderableChunksMixin {
    @ModifyArg(method = "<init>", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/chunk/Octree;<init>(Lnet/minecraft/util/math/ChunkSectionPos;III)V"))
    private int queuebot$treeSize(int distance) {
        return Weitsicht.chunks() > 0 ? Math.max(distance, 8) : distance;
    }
}
