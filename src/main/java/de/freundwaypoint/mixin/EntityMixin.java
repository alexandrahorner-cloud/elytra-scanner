package de.freundwaypoint.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.freundwaypoint.FreundWaypoint;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leuchtfarbe des Freundes: rot. */
@Mixin(Entity.class)
public class EntityMixin {
    @ModifyReturnValue(method = "getTeamColorValue", at = @At("RETURN"))
    private int freundwaypoint$red(int color) {
        return FreundWaypoint.isFriend((Entity) (Object) this) ? 0xFF2020 : color;
    }
}
