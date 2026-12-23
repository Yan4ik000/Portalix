package dev.portalix.client.mixin.carry;

import dev.portalix.client.PortalixClient;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class HeldEntityMixin {
  @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
  private void portalix$visible(
      Entity entity,
      Frustum frustum,
      double x,
      double y,
      double z,
      CallbackInfoReturnable<Boolean> result) {
    if (PortalixClient.carryController().predicted(entity)) {
      result.setReturnValue(
          frustum.isVisible(PortalixClient.carryController().predictedBounds(entity)));
    }
  }
}
