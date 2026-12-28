package de.elytrascanner.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.elytrascanner.Weitsicht;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Alles hinter dieser Entfernung schneidet Minecraft ab, bei wenig Render Distance schon nach wenigen hundert Blöcken. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @ModifyReturnValue(method = "getFarPlaneDistance", at = @At("RETURN"))
    private float queuebot$farPlane(float distance) {
        return Weitsicht.chunks() > 0 ? Math.max(distance, Weitsicht.blocks() * 1.5f) : distance;
    }
}
