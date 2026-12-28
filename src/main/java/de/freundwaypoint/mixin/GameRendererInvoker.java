package de.freundwaypoint.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Echtes Sichtfeld inklusive Zoom und Sprint. */
@Mixin(GameRenderer.class)
public interface GameRendererInvoker {
    @Invoker("getFov")
    float freundwaypoint$getFov(Camera camera, float tickProgress, boolean changingFov);
}
