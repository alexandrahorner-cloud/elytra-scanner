package de.elytrascanner.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.elytrascanner.Weitsicht;
import net.minecraft.client.network.OtherClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Andere Spieler bis zur eingestellten Weite zeichnen, sofern der Server sie schickt. */
@Mixin(OtherClientPlayerEntity.class)
public class OtherClientPlayerEntityMixin {
    @ModifyReturnValue(method = "shouldRender(D)Z", at = @At("RETURN"))
    private boolean queuebot$farPlayers(boolean visible, double squaredDistance) {
        double blocks = Weitsicht.blocks();
        return visible || squaredDistance < blocks * blocks;
    }
}
