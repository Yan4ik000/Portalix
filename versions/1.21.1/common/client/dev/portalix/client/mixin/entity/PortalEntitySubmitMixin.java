package dev.portalix.client.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.portal.entity.PortalEntityRenderHooks;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class PortalEntitySubmitMixin {
  @WrapOperation(method = "renderEntity", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
  private void portalix$render(EntityRenderDispatcher dispatcher, Entity entity, double x, double y,
      double z, float yaw, float partial, PoseStack poses, MultiBufferSource buffers, int light,
      Operation<Void> original, @Local(argsOnly = true, ordinal = 0) double eyeX,
      @Local(argsOnly = true, ordinal = 1) double eyeY, @Local(argsOnly = true, ordinal = 2) double eyeZ) {
    PortalEntityRenderHooks.render(dispatcher, entity, new Vec3(eyeX, eyeY, eyeZ),
        x, y, z, yaw, partial, poses, buffers, light, original);
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
  private boolean portalix$remoteSection(LevelRenderer renderer, BlockPos position,
      Operation<Boolean> original, @Local Entity entity) {
    // The carried model covers a newly occupied section until its first mesh is ready.
    return entity instanceof CarriedBlock || PortalEntityScenes.isManaged(entity)
        || original.call(renderer, position);
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/Camera;isDetached()Z"))
  private boolean portalix$cameraSlice(Camera camera, Operation<Boolean> original) {
    return original.call(camera) || PortalEntityScenes.isManaged(camera.getEntity());
  }
}
