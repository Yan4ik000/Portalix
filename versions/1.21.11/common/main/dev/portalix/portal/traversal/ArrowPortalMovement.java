package dev.portalix.portal.traversal;

import dev.portalix.compat.java.ScopedValue;
import dev.portalix.portal.query.PortalRaycast;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ArrowPortalMovement {
  private static final ScopedValue<Arrival> ARRIVAL = ScopedValue.newInstance();

  private ArrowPortalMovement() {}

  public static void move(
      AbstractArrow arrow, PortalRaycast.Result trace, double movementLength,
      Consumer<BlockHitResult> step) {
    double distance = 0;
    for (int i = 0; i < trace.links().size(); i++) {
      var segment = trace.segments().get(i);
      distance += segment.from().distanceTo(segment.to());
      Vec3 plane = segment.to();
      var boundary = BlockHitResult.miss(
          plane, Direction.getApproximateNearest(arrow.getDeltaMovement()), BlockPos.containing(plane));
      if (i == 0) step.accept(boundary);
      else stepFromExit(arrow, boundary, step);
      if (!arrow.isAlive() || arrow.position().distanceToSqr(plane) > 1e-12) return;
      ProjectilePortalMovement.cross(arrow, trace.links().get(i), plane, Math.clamp(distance / movementLength, 0, 1));
    }
    stepFromExit(arrow, (BlockHitResult) trace.hit(), step);
  }

  private static void stepFromExit(AbstractArrow arrow, BlockHitResult hit, Consumer<BlockHitResult> step) {
    ScopedValue.where(ARRIVAL, new Arrival(arrow)).run(() -> step.accept(hit));
  }

  public static boolean consumeArrival(Entity source) {
    var arrival = ARRIVAL.orElse(null);
    if (arrival == null || arrival.arrow != source || arrival.consumed) return false;
    arrival.consumed = true;
    return true;
  }

  private static final class Arrival {
    final AbstractArrow arrow;
    boolean consumed;

    Arrival(AbstractArrow arrow) {
      this.arrow = arrow;
    }
  }
}
