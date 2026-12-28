package dev.portalix.carry;

import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalTraversalReadiness;
import dev.portalix.portal.traversal.WorldCollisionShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class BlockLanding {
  static final int SLIDE_TICKS = 5;

  private BlockLanding() {}

  public static double slideProgress(double ticks) {
    double t = Math.clamp(ticks / SLIDE_TICKS, 0, 1);
    return t * t * (3 - 2 * t);
  }

  static @Nullable BlockPos nearest(CarriedBlock block, ServerLevel level, ServerPlayer player) {
    var feet = block.position();
    var bounds = block.getBoundingBox();
    var axis = CarryBlockRules.partner(block.state());
    // A door's pivot lies on the panel, but its candidate cells follow the whole doorway.
    if (axis == Direction.UP) {
      var offset = block.partOffset(0);
      bounds = bounds.move(offset).inflate(Math.abs(offset.x), 0, Math.abs(offset.z));
    }
    var first = BlockPos.containing(bounds.minX, feet.y + 1e-7, bounds.minZ);
    var last = BlockPos.containing(bounds.maxX, feet.y + 1e-7, bounds.maxZ);
    BlockPos nearest = null;
    double best = Double.POSITIVE_INFINITY;
    // Either end can touch a ledge, regardless of which half is the anchor.
    for (var pos : BlockPos.betweenClosed(first, last)) {
      for (int i = 0; i < (axis == null || axis == Direction.UP ? 1 : 2); i++) {
        var base = i == 0 ? pos : pos.relative(axis.getOpposite());
        var delta = block.feet(base).subtract(feet);
        if (delta.lengthSqr() >= best || !canPlace(block, level, base)
            || !mayModify(block, player, level, base)
            || !clearPath(block, delta)) continue;
        nearest = base.immutable();
        best = delta.lengthSqr();
      }
    }
    return nearest;
  }

  static boolean canPlace(CarriedBlock block, ServerLevel level, BlockPos base) {
    for (int i = 0; i < block.parts(); i++) {
      if (CarriedBlockData.placementState(level, block.cell(base, i), block, i, true) == null) return false;
    }
    return true;
  }

  static boolean mayModify(CarriedBlock block, ServerPlayer player, ServerLevel level, BlockPos base) {
    for (int i = 0; i < block.parts(); i++) {
      if (!CarryBlockRules.mayModify(player, level, block.cell(base, i))) return false;
    }
    return true;
  }

  static boolean clearPath(CarriedBlock block, Vec3 delta) {
    var hull = block.getBoundingBox().deflate(1e-7);
    return CarryCollisionSweep.clear(hull, delta, WorldCollisionShapes.boxes(block, hull.expandTowards(delta)));
  }

  static @Nullable BlockPos dropCell(CarriedBlock block, ServerLevel level, int part) {
    var hull = block.getBoundingBox();
    var pivot = hull.getCenter();
    var center = CarryBlockRules.partner(block.state()) == Direction.UP
        ? pivot.add(0, part - .5, 0) : pivot.add(block.partOffset(part));
    var point = center;
    // The joint stays in the source space. Each end can be through a different opening.
    for (var link : PortalTopology.intersecting(level, hull)) {
      var face = link.entrance().endpoint();
      if (PortalAperture.signedDistance(face, pivot) < -PortalAperture.PLANE_EPSILON
          || !PortalAperture.touches(face, hull)) continue;
      double distance = PortalAperture.signedDistance(face, center);
      if (distance >= PortalAperture.PLANE_EPSILON) continue;
      if (distance < -PortalAperture.PLANE_EPSILON && PortalAperture.containsPassage(face, center)
          && PortalTraversalReadiness.ready(block, link)) {
        point = link.transform().point(center);
        break;
      }
      // Round a center on the plane into the open cell, including on negative axes.
      double inset = PortalAperture.PLANE_EPSILON - PortalAperture.signedDistance(face, point);
      if (inset > 0) point = point.add(face.normal().scale(inset));
    }
    var cell = BlockPos.containing(point);
    if (clearForDrops(level, cell)) return cell;
    // Vanilla scatters the contents across the cell. A slab or a fence can occupy part of it.
    BlockPos nearest = null;
    double best = Double.POSITIVE_INFINITY;
    for (var direction : Direction.values()) {
      var next = cell.relative(direction);
      double distance = point.distanceToSqr(Vec3.atCenterOf(next));
      if (distance < best && clearForDrops(level, next)) {
        nearest = next;
        best = distance;
      }
    }
    return nearest;
  }

  private static boolean clearForDrops(ServerLevel level, BlockPos pos) {
    return CarryBlockRules.inBounds(level, pos)
        && !level.getBlockCollisions(null, new AABB(pos).deflate(1e-7)).iterator().hasNext();
  }
}
