package dev.portalix.portal.geometry;

import static dev.portalix.portal.geometry.ConvexPolyhedron.EPSILON;

import dev.portalix.compat.minecraft.Vectors;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Intersect the time intervals of overlap on all separating axes, in tie-breaking order. */
final class ConvexSweep {
  static final List<Vec3> BOX_AXES =
      List.of(Vectors.X_AXIS, Vectors.Y_AXIS, Vectors.Z_AXIS);

  record Projection(Vec3 axis, double min, double max) {}

  private final Vec3 displacement;
  private double enter = Double.NEGATIVE_INFINITY;
  private double leave = Double.POSITIVE_INFINITY;
  private double penetration = Double.POSITIVE_INFINITY;
  private Vec3 hitAxis = Vec3.ZERO;
  private Vec3 escapeAxis = Vec3.ZERO;
  private boolean flipHit;
  private boolean flipEscape;
  private boolean overlapping = true;

  ConvexSweep(Vec3 displacement) {
    this.displacement = displacement;
  }

  boolean test(AABB box, AABB bounds) {
    return test(BOX_AXES.get(0), box.minX, box.maxX, bounds.minX, bounds.maxX)
        && test(BOX_AXES.get(1), box.minY, box.maxY, bounds.minY, bounds.maxY)
        && test(BOX_AXES.get(2), box.minZ, box.maxZ, bounds.minZ, bounds.maxZ);
  }

  boolean test(AABB box, Projection obstacle) {
    // Project the two support corners directly. Keeping the original dot-product
    // order avoids cancellation from converting to center/radius at the world border.
    Vec3 axis = obstacle.axis;
    double min = axis.x * (axis.x < 0 ? box.maxX : box.minX)
        + axis.y * (axis.y < 0 ? box.maxY : box.minY)
        + axis.z * (axis.z < 0 ? box.maxZ : box.minZ);
    double max = axis.x * (axis.x < 0 ? box.minX : box.maxX)
        + axis.y * (axis.y < 0 ? box.minY : box.maxY)
        + axis.z * (axis.z < 0 ? box.minZ : box.maxZ);
    return test(axis, min, max, obstacle.min, obstacle.max);
  }

  boolean test(Vec3 axis, double moverMin, double moverMax, double obstacleMin, double obstacleMax) {
    boolean separated = moverMax <= obstacleMin + EPSILON || obstacleMax <= moverMin + EPSILON;
    if (separated) overlapping = false;
    if (overlapping) {
      if (moverMax - obstacleMin < penetration) {
        penetration = moverMax - obstacleMin;
        escapeAxis = axis;
        flipEscape = true;
      }
      if (obstacleMax - moverMin < penetration) {
        penetration = obstacleMax - moverMin;
        escapeAxis = axis;
        flipEscape = false;
      }
    }
    // Projected displacement per step (not per second); enter/leave are normalized fractions.
    double stepProjection = displacement.dot(axis);
    if (Math.abs(stepProjection) < EPSILON) return !separated;
    double axisEnter = (obstacleMin - moverMax) / stepProjection;
    double axisLeave = (obstacleMax - moverMin) / stepProjection;
    if (axisEnter > axisLeave) {
      double swap = axisEnter;
      axisEnter = axisLeave;
      axisLeave = swap;
    }
    if (axisEnter > enter) {
      enter = axisEnter;
      hitAxis = axis;
      flipHit = stepProjection > 0;
    }
    leave = Math.min(leave, axisLeave);
    return enter <= leave && enter <= 1;
  }

  /** Returns the hit with contact normal pointing from the obstacle toward the moving body. */
  Optional<ConvexPolyhedron.Hit> hit() {
    if (leave <= EPSILON || !overlapping && enter < -EPSILON) return Optional.empty();
    var axis = overlapping ? escapeAxis : hitAxis;
    var normal = (overlapping ? flipEscape : flipHit) ? axis.scale(-1) : axis;
    return Optional.of(new ConvexPolyhedron.Hit(Math.max(0, enter), normal, overlapping));
  }
}
