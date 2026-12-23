package dev.portalix.mixin.projectile;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractArrow.class)
public abstract class ArrowPortalRayMixin {
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
  private BlockHitResult portalix$captureRay(Level level, ClipContext context, Operation<BlockHitResult> original,
      @Share("trace") LocalRef<PortalRaycast.Result> trace) {
    var hit = original.call(level, context);
    var arrow = (AbstractArrow) (Object) this;
    if (arrow.isNoPhysics()) return hit;
    Vec3 from = context.getFrom();
    var route = PortalRaycast.castArrow(arrow, from, context.getTo().subtract(from), hit);
    trace.set(route);
    return route == null ? hit : (BlockHitResult) route.hit();
  }

  // The vanilla piercing loop may query the same leg several times. Advance only after
  // it has exhausted every target before the next portal, preserving native impact hooks.
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/projectile/AbstractArrow;findHitEntity(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/EntityHitResult;"))
  private EntityHitResult portalix$segments(AbstractArrow arrow, Vec3 from, Vec3 to,
      Operation<EntityHitResult> original, @Share("trace") LocalRef<PortalRaycast.Result> trace,
      @Share("leg") LocalIntRef leg, @Share("distance") LocalDoubleRef distance) {
    var route = trace.get();
    if (route == null) return original.call(arrow, from, to);
    while (leg.get() < route.segments().size()) {
      int index = leg.get();
      var segment = route.segments().get(index);
      EntityHitResult hit = index == 0 ? original.call(arrow, segment.from(), segment.to())
          : PortalRaycast.atExit(arrow, () -> original.call(arrow, segment.from(), segment.to()));
      if (hit != null || index == route.links().size()) return hit;
      distance.set(distance.get() + segment.from().distanceTo(segment.to()));
      ProjectilePortalMovement.cross(arrow, route.links().get(index), segment.to(),
          Math.clamp(distance.get() / arrow.getDeltaMovement().length(), 0, 1));
      leg.set(index + 1);
    }
    return null;
  }

  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/projectile/AbstractArrow;setPos(DDD)V"))
  private void portalix$remainingDistance(AbstractArrow arrow, double x, double y, double z,
      Operation<Void> original, @Share("trace") LocalRef<PortalRaycast.Result> trace,
      @Share("leg") LocalIntRef leg) {
    var route = trace.get();
    if (route != null && leg.get() == route.links().size() && route.hit().getType() == HitResult.Type.MISS) {
      Vec3 end = route.hit().getLocation();
      original.call(arrow, end.x, end.y, end.z);
    } else original.call(arrow, x, y, z);
  }
}
