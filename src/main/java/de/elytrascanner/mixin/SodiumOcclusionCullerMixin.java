package de.elytrascanner.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.elytrascanner.Weitsicht;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Derselbe Höhenvergleich in Sodium. Wird ohne Sodium einfach übersprungen. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller", remap = false)
public class SodiumOcclusionCullerMixin {
    // require = 0: eine andere Sodium-Version soll das Spiel nicht abstürzen lassen
    @ModifyExpressionValue(method = "isWithinRenderDistance", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;abs(F)F", remap = false))
    private static float queuebot$verticalDistance(float height) {
        return height < Weitsicht.blocks() ? 0.0f : height;
    }
}
