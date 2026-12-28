package de.elytrascanner.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import de.elytrascanner.Weitsicht;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

/** Weitsicht: schiebt den Nebel nach hinten, damit man von hoch oben den Boden sieht. */
@Mixin(value = FogRenderer.class, priority = 500) // vor Sodium, das die Werte an derselben Stelle kopiert
public class FogRendererMixin {
    private static final String APPLY = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V";

    /** Für Sodium: es liest die Werte aus FogData und nicht aus den Argumenten unten. */
    @Inject(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;" + APPLY))
    private void queuebot$fogData(Camera camera, int distance, RenderTickCounter counter, float darkness,
                                  ClientWorld world, CallbackInfoReturnable<Vector4f> cir, @Local FogData fog) {
        fog.environmentalStart = queuebot$start(fog.environmentalStart, fog.environmentalEnd);
        fog.environmentalEnd = queuebot$end(fog.environmentalEnd);
        fog.renderDistanceStart = Math.max(fog.renderDistanceStart, Weitsicht.blocks() - 16.0f);
        fog.renderDistanceEnd = Math.max(fog.renderDistanceEnd, Weitsicht.blocks());
    }

    // Für Minecraft ohne Sodium.
    // float-Argumente: 0 = Umgebung Start, 1 = Umgebung Ende, 2 = Sichtweite Start, 3 = Sichtweite Ende
    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float queuebot$environmentStart(float start, ByteBuffer buffer, int position, Vector4f color,
                                            float originalStart, float end) {
        return queuebot$start(start, end);
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float queuebot$environmentEnd(float end) {
        return queuebot$end(end);
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float queuebot$renderStart(float start) {
        return Math.max(start, Weitsicht.blocks() - 16.0f);
    }

    @ModifyVariable(method = APPLY, at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float queuebot$renderEnd(float end) {
        return Math.max(end, Weitsicht.blocks());
    }

    // Nur normale Luft anpassen, Wasser, Lava, Nether und Blindheit bleiben unverändert
    private static float queuebot$start(float start, float end) {
        // Dunst erst spät beginnen lassen, sonst wirkt der Boden von oben milchig
        return end >= 512.0f ? Math.max(start, Weitsicht.blocks() * 0.85f) : start;
    }

    private static float queuebot$end(float end) {
        return end >= 512.0f ? Math.max(end, Weitsicht.blocks()) : end;
    }
}
