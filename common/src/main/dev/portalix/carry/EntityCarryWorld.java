package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import dev.portalix.portal.traversal.WorldCollisionShapes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public record EntityCarryWorld(Entity entity, List<PortalLink> frame) implements CarryCollisionWorld {
  private static final double ALIGNMENT_RANGE = .25;

  public EntityCarryWorld(Entity entity) {
    this(entity, List.of());
  }

  @Override
  public AABB bounds() {
    var hull = entity.getBoundingBox();
    if (entity instanceof CarriedBlock block) {
      for (var link : frame) hull = block.exitHull(hull, link);
    }
    return hull;
  }

  @Override
  public List<AABB> obstacles(AABB query, int maxShapes, int maxBoxes) {
    List<AABB> result = new ArrayList<>();
    int shapes = 0;
    for (VoxelShape shape : WorldCollisionShapes.solidShapes(entity, query)) {
      if (++shapes > maxShapes || !add(result, shape, maxBoxes)) return null;
    }
    var border = WorldCollisionShapes.borderBoxes(entity.level().getWorldBorder(), query);
    if (!border.isEmpty() && (shapes >= maxShapes || result.size() + border.size() > maxBoxes)) return null;
    result.addAll(border);
    return result;
  }

  private static boolean add(List<AABB> result, VoxelShape shape, int maxBoxes) {
    for (AABB box : shape.toAabbs()) {
      if (result.size() >= maxBoxes) return false;
      result.add(box);
    }
    return true;
  }

  @Override
  public CarryCollisionSweep.Result sweep(Vec3 center, Vec3 desired, CarryAnchor.@Nullable Goal goal) {
    Vec3 delta = desired.subtract(center);
    AABB bounds = bounds();
    AABB hull = bounds.move(center.subtract(bounds.getCenter()));
    return PortalHullSweep.move(entity, hull, delta, goal);
  }

  @Override
  public @Nullable Vec3 fitOpening(Vec3 center, Vec3 desired) {
    if (!(entity instanceof CarriedBlock)) return null;
    var bounds = bounds();
    // The front of a long block reaches the jamb before the aim crosses.
    // Keep guiding the same narrow axis until the trailing end clears it.
    var approach = bounds.move(center.subtract(bounds.getCenter())).inflate(ALIGNMENT_RANGE);
    var link = PortalEntityCollisions.intersectingPortal(entity, approach, desired.subtract(center));
    if (link != null && link.entrance().endpoint().normal().y == 0) {
      var face = link.entrance().endpoint();
      var aligned = PortalAperture.fitInsideFace(face, bounds, desired);
      if (aligned.isPresent()) {
        var point = aligned.get();
        double clearance = face.width() * .5 - PortalAperture.supportRadius(bounds, face.right());
        if (clearance <= CarryAnchor.SWEEP_MARGIN)
          point = point.subtract(face.right().scale(point.subtract(face.center()).dot(face.right())));
        if (!point.equals(desired) && point.distanceToSqr(desired) <= ALIGNMENT_RANGE * ALIGNMENT_RANGE)
          return point;
      }
    }

    // At a bend only the floor and ceiling may oppose each other. Center on
    // each tight axis independently and let the sweep slide along the others.
    var hull = bounds.move(desired.subtract(bounds.getCenter())).deflate(1e-7);
    var first = BlockPos.containing(hull.minX, hull.minY, hull.minZ);
    var last = BlockPos.containing(hull.maxX, hull.maxY, hull.maxZ);
    var level = entity.level();
    var context = CollisionContext.of(entity);
    Vec3 fit = null;
    for (var cell : BlockPos.betweenClosed(first, last)) {
      if (!level.getBlockState(cell).getCollisionShape(level, cell, context).isEmpty()) continue;
      var middle = Vec3.atCenterOf(cell);
      var offset = desired.subtract(middle);
      boolean x = Math.abs(offset.x) <= ALIGNMENT_RANGE
          && tight(cell, Direction.EAST, hull.move(-offset.x, 0, 0), context);
      boolean y = Math.abs(offset.y) <= ALIGNMENT_RANGE
          && tight(cell, Direction.UP, hull.move(0, -offset.y, 0), context);
      boolean z = Math.abs(offset.z) <= ALIGNMENT_RANGE
          && tight(cell, Direction.SOUTH, hull.move(0, 0, -offset.z), context);
      if (!x && !y && !z || x && y && z) continue;
      if (fit == null) fit = desired;
      fit = new Vec3(x ? middle.x : fit.x, y ? middle.y : fit.y, z ? middle.z : fit.z);
    }
    return fit != null && !touchesPortal(center, fit) ? fit : null;
  }

  // A path blocks sideways motion only below its top face. Probe from the
  // center on this axis, keeping the hull at its aimed position on the others.
  private boolean tight(BlockPos cell, Direction positive, AABB centered, CollisionContext context) {
    return blocked(cell.relative(positive), positive.getAxis(), centered, context, ALIGNMENT_RANGE)
        && blocked(cell.relative(positive.getOpposite()), positive.getAxis(), centered, context, -ALIGNMENT_RANGE);
  }

  private boolean blocked(BlockPos pos, Direction.Axis axis, AABB hull, CollisionContext context, double distance) {
    var level = entity.level();
    var shape = level.getBlockState(pos).getCollisionShape(level, pos, context);
    if (shape.isEmpty()) return false;
    var local = hull.move(-pos.getX(), -pos.getY(), -pos.getZ());
    return shape.collide(axis, local, distance) != distance;
  }

  @Override
  public boolean touchesPortal(Vec3 center, Vec3 desired) {
    AABB bounds = bounds();
    return PortalEntityCollisions.intersectingPortal(
            entity, bounds.move(center.subtract(bounds.getCenter())), desired.subtract(center))
        != null;
  }
}
