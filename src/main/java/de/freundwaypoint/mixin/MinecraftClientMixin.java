package de.freundwaypoint.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.freundwaypoint.FreundWaypoint;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Eingetragene Freunde leuchten, wenn es so eingestellt ist. */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @ModifyReturnValue(method = "hasOutline", at = @At("RETURN"))
    private boolean freundwaypoint$glow(boolean outline, Entity entity) {
        return outline || FreundWaypoint.isGlowing(entity);
    }
}
