package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.query.PortalInteractionPath;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(UseOnContext.class)
abstract class PortalPlacementRotationMixin {
  @Shadow @Final private BlockHitResult hitResult;

  @WrapOperation(
      method = "getRotation",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getYRot()F"))
  private float portalix$placementYaw(Player player, Operation<Float> original) {
    float yaw = original.call(player);
    float pitch = player.getXRot();
    for (var link : PortalInteractionPath.placement(player, hitResult)) {
      var angles = PortalLookAngles.transform(link.transform(), yaw, pitch);
      yaw = angles.yaw();
      pitch = angles.pitch();
    }
    return yaw;
  }
}
