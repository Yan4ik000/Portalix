package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.WorldCollisionShapes;
import java.util.function.IntPredicate;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

final class BlockTurn {
  private static final int THRESHOLD = 50;
  private float lastYaw;
  private double deviation;

  BlockTurn(float yaw) {
    lastYaw = yaw;
  }

  static boolean directional(BlockState state) {
    // A wall or fence can rotate its connections without having an orientation of its own.
    return (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
        || state.hasProperty(BlockStateProperties.FACING)
        || state.hasProperty(BlockStateProperties.FACING_HOPPER)
        || state.hasProperty(BlockStateProperties.AXIS)
        || state.hasProperty(BlockStateProperties.HORIZONTAL_AXIS)
        || state.hasProperty(BlockStateProperties.ORIENTATION)
        || state.hasProperty(BlockStateProperties.ROTATION_16))
        && state.rotate(Rotation.CLOCKWISE_90) != state;
  }

  static Rotation rotation(int steps) {
    return switch (steps & 3) {
      case 1 -> Rotation.CLOCKWISE_90;
      case 2 -> Rotation.CLOCKWISE_180;
      case 3 -> Rotation.COUNTERCLOCKWISE_90;
      default -> Rotation.NONE;
    };
  }

  void rebase(float delta) {
    // The change of coordinate frame must not consume the player's unfinished turn.
    lastYaw += delta;
  }

  int advance(float yaw, int current, IntPredicate clear) {
    double delta = (double) yaw - lastYaw;
    lastYaw = yaw;
    deviation += delta == 180 ? delta : Mth.wrapDegrees(delta);
    if (Math.abs(deviation) < THRESHOLD) return current;
    int steps = (int) Math.copySign(1 + (Math.abs(deviation) - THRESHOLD) / 90, deviation);
    // A blocked turn keeps its reference until there is room or the player turns back.
    if (!clear.test(steps)) {
      deviation = Mth.wrapDegrees(deviation);
      return current;
    }
    deviation -= steps * 90;
    return current + steps;
  }

  static int portalSteps(PortalLink link) {
    // Both right vectors are horizontal, even when the sightline leaves vertically.
    // The portal transform maps entrance right to the negative of exit right.
    var before = link.entrance().endpoint().right();
    var after = link.exit().endpoint().right().scale(-1);
    double angle = Math.atan2(before.x * after.z - before.z * after.x, before.dot(after));
    return (int) Math.rint(angle / (Math.PI * .5));
  }

  static AABB swapAxes(AABB box) {
    return AABB.ofSize(box.getCenter(), box.getZsize(), box.getYsize(), box.getXsize());
  }

  static boolean clear(CarriedBlock block, int steps) {
    var box = CarriedBlock.modelBounds(block.getBoundingBox());
    var center = box.getCenter();
    double x = box.getXsize() * .5, z = box.getZsize() * .5;
    double radius = Math.hypot(x, z);
    var sweep = AABB.ofSize(center, 2 * radius, box.getYsize(), 2 * radius);
    double angle = Math.abs(steps) * (Math.PI / 2);
    for (var obstacle : WorldCollisionShapes.boxes(block, sweep)) {
      if (obstacle.maxY <= sweep.minY || obstacle.minY >= sweep.maxY) continue;
      if (clearArc(x, z, obstacle.move(-center.x, 0, -center.z), steps > 0) < angle) return false;
    }
    return true;
  }

  static double clearArc(double x, double z, AABB obstacle, boolean clockwise) {
    double left = obstacle.minX, right = obstacle.maxX;
    double near = clockwise ? obstacle.minZ : -obstacle.maxZ;
    double far = clockwise ? obstacle.maxZ : -obstacle.minZ;
    double dx = Math.max(0, Math.max(left, -right)), dz = Math.max(0, Math.max(near, -far));
    if (dx * dx + dz * dz >= x * x + z * z) return Double.POSITIVE_INFINITY;
    // At 90 degrees the extents swap. At 180 the occupied rectangle repeats.
    double first = contactAngle(x, z, left, right, near, far, dx, dz);
    if (Double.isFinite(first)) return first;
    return Math.PI / 2 + contactAngle(z, x, left, right, near, far, dx, dz);
  }

  private static double contactAngle(double x, double z, double left, double right,
      double near, double far, double dx, double dz) {
    // The world-axis projections overlap in a single interval within this quarter turn.
    double enter = Math.max(clearAngle(x, z, dx), clearAngle(z, x, dz));
    double leave = Math.PI / 2 - Math.max(clearAngle(z, x, dx), clearAngle(x, z, dz));
    if (enter >= leave) return Double.POSITIVE_INFINITY;

    // A corner can still be outside a rotating face. Only one such face can separate
    // the boxes at a time: the nearest point is inside the sweep's circumscribed circle.
    double cos = Math.cos(enter), sin = Math.sin(enter);
    enter = Math.max(enter, faceContact(left, near, x, cos, sin));
    enter = Math.max(enter, faceContact(-right, -far, x, cos, sin));
    enter = Math.max(enter, faceContact(near, -right, z, cos, sin));
    enter = Math.max(enter, faceContact(-far, left, z, cos, sin));
    return enter < leave ? enter : Double.POSITIVE_INFINITY;
  }

  private static double faceContact(double a, double b, double half, double cos, double sin) {
    if (a * cos + b * sin < half - 1e-12) return 0;
    return Math.atan2(b, a) + Math.acos(Math.min(1, half / Math.hypot(a, b)));
  }

  static double clearAngle(double half, double other, double space) {
    if (space <= half) return 0;
    double radius = Math.hypot(half, other);
    if (space >= radius) return Double.POSITIVE_INFINITY;
    return Math.atan2(other, half) - Math.acos(space / radius);
  }
}
