package dev.portalix.client.mixin.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.client.renderer.MultiBufferSource;
import dev.portalix.portal.traversal.PortalProjectileRotation;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownTridentRenderer.class)
abstract class PortalTridentModelRotationMixin {
  @Inject(
      method =
          "render(Lnet/minecraft/world/entity/projectile/ThrownTrident;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
          ordinal = 0, shift = At.Shift.AFTER),
      require = 1, allow = 1)
  private void portalix$rotateModel(
      ThrownTrident entity, float yaw, float partial, PoseStack poses, MultiBufferSource source,
      int light, CallbackInfo callback) {
    var rotation = PortalProjectileRotation.modelRotation(entity, partial);
    if (rotation != null) poses.mulPose(rotation);
  }
}
