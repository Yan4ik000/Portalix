package dev.portalix.client.mixin.interaction;

import dev.portalix.client.portal.PortalMousePicking;
import dev.portalix.client.portal.camera.PortalCameraController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class PortalPickingMixin {
  @Inject(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At("HEAD"), cancellable = true)
  private void portalix$pick(
      Entity cameraEntity, double blockReach, double entityReach, float partial,
       CallbackInfoReturnable<HitResult> callback) {
    var player = Minecraft.getInstance().player;
    PortalMousePicking.select(null);
    if (cameraEntity != player) return;
    var pose = PortalCameraController.raycast(partial);
    if (pose == null) return;
    var ray = PortalMousePicking.pick(player, pose, blockReach, entityReach);
    if (ray == null) return;
    if (ray.hit().getType() != HitResult.Type.MISS) PortalMousePicking.select(ray, pose.spacePath());
    callback.setReturnValue(ray.hit());
  }
}
