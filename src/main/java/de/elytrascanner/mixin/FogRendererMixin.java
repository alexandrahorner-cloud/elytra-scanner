package de.elytrascanner.mixin;

import de.elytrascanner.Weitsicht;
import net.minecraft.client.render.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.nio.ByteBuffer;

/** Weitsicht: schiebt den Nebel nach hinten, damit man von hoch oben den Boden sieht. */
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    private static final String APPLY = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V";

    // float-Argumente: 0 = Umgebung Start, 1 = Umgebung Ende, 2 = Sichtweite Start, 3 = Sichtweite Ende
    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float queuebot$environmentStart(float start, ByteBuffer buffer, int position, Vector4f color,
                                            float originalStart, float end) {
        // Dunst erst spät beginnen lassen, sonst wirkt der Boden von oben milchig
        return end >= 512.0f ? Math.max(start, Weitsicht.blocks() * 0.6f) : start;
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float queuebot$environmentEnd(float end) {
        // Nur normale Luft anpassen, Wasser, Lava und Blindheit bleiben unverändert
        return end >= 512.0f ? Math.max(end, Weitsicht.blocks()) : end;
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float queuebot$renderStart(float start) {
        return Math.max(start, Weitsicht.blocks() - 16.0f);
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float queuebot$renderEnd(float end) {
        return Math.max(end, Weitsicht.blocks());
    }
}
