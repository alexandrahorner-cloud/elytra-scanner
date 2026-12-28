package de.freundwaypoint.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.freundwaypoint.FreundWaypoint;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Den Freund so weit zeichnen, wie der Server ihn schickt. */
@Mixin(OtherClientPlayerEntity.class)
public class OtherClientPlayerEntityMixin {
    @ModifyReturnValue(method = "shouldRender(D)Z", at = @At("RETURN"))
    private boolean freundwaypoint$farFriend(boolean visible) {
        return visible || FreundWaypoint.isFriend((Entity) (Object) this);
    }
}
