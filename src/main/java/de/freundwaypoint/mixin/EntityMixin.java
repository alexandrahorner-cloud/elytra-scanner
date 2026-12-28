package de.freundwaypoint.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.freundwaypoint.FreundWaypoint;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leuchtfarbe des Freundes. */
@Mixin(Entity.class)
public class EntityMixin {
    @ModifyReturnValue(method = "getTeamColorValue", at = @At("RETURN"))
    private int freundwaypoint$color(int color) {
        if (!FreundWaypoint.isGlowing((Entity) (Object) this)) return color;
        return FreundWaypoint.config.style(FreundWaypoint.friendName((Entity) (Object) this)).glowColor;
    }
}
