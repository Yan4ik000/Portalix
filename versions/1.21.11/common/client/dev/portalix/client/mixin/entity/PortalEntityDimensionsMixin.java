package dev.portalix.client.mixin.entity;

import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class PortalEntityDimensionsMixin {
  // Inventory previews extract the same model state without going through the level renderer.
  @Inject(method = "extractRenderState", at = @At("TAIL"))
  private void portalix$bodyDimensions(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
    if (!PortalPassagePose.compact(entity)) return;
    var dimensions = PortalPassagePose.interactionDimensions(entity);
    state.boundingBoxWidth = dimensions.width();
    state.boundingBoxHeight = dimensions.height();
    state.eyeHeight = dimensions.eyeHeight();
  }
}
