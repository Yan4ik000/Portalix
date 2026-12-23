package dev.portalix.client.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.portal.entity.PortalEntityRenderHooks;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Display;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DisplayRenderer.class)
abstract class PortalDisplayOrientationMixin {
  @Shadow @Final private EntityRenderDispatcher entityRenderDispatcher;

  // Displays read camera angles directly, bypassing the dispatcher orientation used by name tags.
  @ModifyExpressionValue(method = "calculateOrientation", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/DisplayRenderer;cameraXRot(Lnet/minecraft/client/Camera;)F"),
      require = 2, allow = 2)
  private float portalix$billboardPitch(float original, @Local(argsOnly = true) Display entity) {
    if (PortalEntityRenderHooks.projection(entity) == null) return original;
    var forward = entityRenderDispatcher.cameraOrientation().transform(new Vector3f(0, 0, -1));
    return (float) Math.toDegrees(Math.atan2(forward.y, Math.hypot(forward.x, forward.z)));
  }

  @ModifyExpressionValue(method = "calculateOrientation", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/DisplayRenderer;cameraYrot(Lnet/minecraft/client/Camera;)F"),
      require = 2, allow = 2)
  private float portalix$billboardYaw(float original, @Local(argsOnly = true) Display entity) {
    if (PortalEntityRenderHooks.projection(entity) == null) return original;
    var forward = entityRenderDispatcher.cameraOrientation().transform(new Vector3f(0, 0, -1));
    return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z)) - 180;
  }
}
