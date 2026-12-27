package dev.portalix.mixin.projectile;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(FireworkRocketEntity.class)
public abstract class FireworkPortalRayMixin {
  @Shadow protected abstract boolean isAttachedToEntity();

  @WrapOperation(
      method = "tick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getHitResultOnMoveVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Lnet/minecraft/world/phys/HitResult;"),
      allow = 1)
  private HitResult portalix$ray(
      Entity entity, Predicate<Entity> targets, Operation<HitResult> original) {
    if (entity.noPhysics || isAttachedToEntity()) return original.call(entity, targets);
    var trace = PortalRaycast.castProjectile(entity, entity.getDeltaMovement(), targets, ClipContext.Block.COLLIDER);
    if (trace == null) return original.call(entity, targets);
    // The rocket already moved. Advance to a remote impact before it explodes, but
    // leave an unobstructed crossing to the next tick's move.
    if (trace.hit().getType() != HitResult.Type.MISS) ProjectilePortalMovement.followRay(entity, trace);
    return trace.hit();
  }

  @WrapOperation(
      method = "tick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
  private void portalix$move(
      FireworkRocketEntity entity, MoverType type, Vec3 movement, Operation<Void> original) {
    // This version checks impacts after native movement.
    ProjectilePortalMovement.captureVelocity(entity);
    ProjectilePortalMovement.move(entity, () -> original.call(entity, type, movement));
  }

  @ModifyArg(
      method = "tick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"),
      slice =
          @Slice(
              from =
                  @At(
                      value = "INVOKE",
                      target =
                          "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V")),
      allow = 1)
  private Vec3 portalix$velocity(Vec3 original) {
    return ProjectilePortalMovement.capturedVelocity((Entity) (Object) this, original);
  }
}
