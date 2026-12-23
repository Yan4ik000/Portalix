package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalInteractionPath;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PortalInteractionRangeMixin {
  @WrapOperation(
      method = {
        "isWithinEntityInteractionRange(Lnet/minecraft/world/entity/Entity;D)Z",
        "doSweepAttack(Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/damagesource/DamageSource;F)V"
      },
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"),
      require = 2,
      allow = 2)
  private AABB portalix$targetBounds(Entity entity, Operation<AABB> original) {
    return PortalPassagePose.interactionBounds(entity, original.call(entity));
  }

  @WrapOperation(
      method = {
        "isWithinBlockInteractionRange",
        "isWithinEntityInteractionRange(Lnet/minecraft/world/phys/AABB;D)Z"
      },
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/phys/AABB;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"),
      require = 2, allow = 2)
  private double portalix$interactionDistance(AABB target, Vec3 eye, Operation<Double> original,
      @Local(ordinal = 1) double range) {
    double direct = original.call(target, eye);
    if (direct < range * range || range <= 0) return direct;
    double routed = PortalInteractionPath.distance((Player) (Object) this, target, range);
    return Math.min(direct, routed * routed);
  }
}
