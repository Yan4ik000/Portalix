package dev.portalix.client.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.entity.PortalEntityRenderHooks;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class PortalEntityDispatcherMixin {
  @Inject(method = "shouldRender", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"),
      cancellable = true)
  private void portalix$visible(Entity entity, Frustum source, double x, double y, double z,
      CallbackInfoReturnable<Boolean> ci) {
    if (PortalEntityScenes.isManaged(entity))
      ci.setReturnValue(PortalEntityScenes.visibleSlice(entity, PortalSceneManager.entityFrustum(source)));
  }

  // Leave the ordinary renderer call unboxed for every entity outside a passage.
  @ModifyArg(method = "shouldRender", index = 1, at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"))
  private Frustum portalix$entityFrustum(Frustum source) {
    return PortalSceneManager.entityFrustum(source);
  }

  // Both LivingEntityRenderer.shouldShowName and EntityRenderer.renderNameTag check this distance.
  @ModifyExpressionValue(
      method = "distanceToSqr(Lnet/minecraft/world/entity/Entity;)D",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 portalix$renderedPosition(Vec3 original, Entity entity) {
    var projection = PortalEntityRenderHooks.projection(entity);
    return projection == null ? original : projection.feet();
  }

  @ModifyExpressionValue(method = "renderFlame", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/Entity;getBbHeight()F"))
  private float portalix$flameHeight(float height, @Local(argsOnly = true) Entity entity) {
    return PortalPassagePose.compact(entity)
        ? PortalPassagePose.interactionDimensions(entity).height() : height;
  }

  @ModifyExpressionValue(method = "renderBlockShadow", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/phys/shapes/VoxelShape;isEmpty()Z"))
  private static boolean portalix$clipFloor(boolean empty, @Local(argsOnly = true) BlockPos pos,
      @Local VoxelShape shape) {
    if (empty) return true;
    double floor = PortalEntityRenderHooks.shadowFloor();
    return pos.getY() <= floor && pos.getY() + shape.bounds().minY <= floor;
  }

  @WrapOperation(method = "render", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;distanceToSqr(DDD)D"))
  private double portalix$distance(EntityRenderDispatcher dispatcher, double x, double y, double z,
      Operation<Double> original, @Local(argsOnly = true) Entity entity) {
    var projection = PortalEntityRenderHooks.projection(entity);
    if (projection == null) return original.call(dispatcher, x, y, z);
    var feet = projection.feet();
    return original.call(dispatcher, feet.x, feet.y, feet.z);
  }

  @WrapOperation(method = "render", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V"))
  private void portalix$shadow(PoseStack poses, MultiBufferSource buffers, Entity entity, float strength,
      float partial, LevelReader level, float radius, Operation<Void> original) {
    var projection = PortalEntityRenderHooks.projection(entity);
    if (projection == null) {
      original.call(poses, buffers, entity, strength, partial, level, radius);
      return;
    }
    if (!PortalEntityRenderHooks.castsShadow(projection)) return;
    var slice = projection.slice();
    var mask = slice.portal() == null ? null
        : new PortalEntityClipMask(slice.portal(), slice.anchor(), slice.replica(), slice.oval(), true);
    poses.pushPose();
    try {
      // The receiving floor is in the destination world, independent of the model's rotation.
      poses.mulPose(projection.rotation().conjugate(new Quaternionf()));
      // Iris wraps the dispatcher's source for entity IDs. Only the original source
      // can flush the geometry while the matching clip planes are still bound.
      if (mask != null) PortalEntityRenderHooks.flush(projection.buffers());
      PortalClipping.withEntity(mask, () -> {
        original.call(poses, buffers, entity, strength, partial, level, radius);
        if (mask != null) PortalEntityRenderHooks.flush(projection.buffers());
      });
    } finally {
      poses.popPose();
    }
  }

  @ModifyExpressionValue(method = "renderShadow", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/util/Mth;lerp(DDD)D", ordinal = 0))
  private static double portalix$x(double value, @Local(argsOnly = true) Entity entity) {
    var projection = PortalEntityRenderHooks.projection(entity);
    return projection == null ? value : projection.feet().x;
  }

  @ModifyExpressionValue(method = "renderShadow", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/util/Mth;lerp(DDD)D", ordinal = 1))
  private static double portalix$y(double value, @Local(argsOnly = true) Entity entity) {
    var projection = PortalEntityRenderHooks.projection(entity);
    return projection == null ? value : projection.feet().y;
  }

  @ModifyExpressionValue(method = "renderShadow", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/util/Mth;lerp(DDD)D", ordinal = 2))
  private static double portalix$z(double value, @Local(argsOnly = true) Entity entity) {
    var projection = PortalEntityRenderHooks.projection(entity);
    return projection == null ? value : projection.feet().z;
  }
}
