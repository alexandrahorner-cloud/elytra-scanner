package de.elytrascanner.mixin;

import de.elytrascanner.Config;
import de.elytrascanner.ElytraScannerClient;
import net.minecraft.client.render.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Weitsicht: schiebt den Nebel nach hinten, damit man von hoch oben den Boden sieht. */
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    private static final String APPLY = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V";

    // float-Argumente: 0 = Umgebung Start, 1 = Umgebung Ende, 2 = Sichtweite Start, 3 = Sichtweite Ende
    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float queuebot$environmentEnd(float end) {
        // Nur normale Luft anpassen, Wasser, Lava und Blindheit bleiben unverändert
        return end >= 512.0f ? Math.max(end, queuebot$blocks()) : end;
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float queuebot$renderStart(float start) {
        return Math.max(start, queuebot$blocks() - 16.0f);
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float queuebot$renderEnd(float end) {
        return Math.max(end, queuebot$blocks());
    }

    private static float queuebot$blocks() {
        Config config = ElytraScannerClient.config;
        if (config == null || !config.viewEnabled) return 0.0f;
        return Math.clamp(config.viewChunks, 10, 100) * 16.0f;
    }
}
