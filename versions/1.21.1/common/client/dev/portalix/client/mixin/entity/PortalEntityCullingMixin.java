package dev.portalix.client.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.joml.FrustumIntersection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
abstract class PortalEntityCullingMixin {
  @ModifyExpressionValue(method = "shouldRender", at = @At(value = "FIELD",
      target = "Lnet/minecraft/world/entity/Entity;noCulling:Z"))
  private boolean portalix$unculled(boolean noCulling, @Local(argsOnly = true) Entity entity,
      @Local(argsOnly = true) Frustum frustum) {
    if (!noCulling && !PortalEntityScenes.visibleThroughPortal(entity)) return false;
    var window = ((PortalFrustumState) frustum).portalix$terrainWindow();
    if (window == null) return true;
    var box = PortalPassagePose.interactionBounds(entity, entity.getBoundingBoxForCulling());
    return window.classifyBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)
        != FrustumIntersection.OUTSIDE;
  }

  @ModifyExpressionValue(method = "shouldRender", at = @At(value = "INVOKE", ordinal = 0,
      target = "Lnet/minecraft/world/entity/Entity;getBoundingBoxForCulling()Lnet/minecraft/world/phys/AABB;"))
  private AABB portalix$bodyBounds(AABB bounds, @Local(argsOnly = true) Entity entity) {
    return PortalPassagePose.interactionBounds(entity, bounds);
  }
}
