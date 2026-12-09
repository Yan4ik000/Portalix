package dev.portalix.portal.geometry;

import dev.portalix.api.PortalEndpoint;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalPenetrationResolver {
  private static final int MAX_QUERY_BLOCKS = 8192;
  private static final int MAX_COLLISION_PAIRS = 16_384;
  private static final int MAX_SEARCH_SPLITS = 100;
  private static final int MAX_REGION_PLANES = 24;
  private static final double SWEEP_INSET = 1e-8;

  private PortalPenetrationResolver() {}

  public sealed interface Resolution permits Displacement, Failure {}

  public record Displacement(Vec3 offset) implements Resolution {}

  public enum Failure implements Resolution { BLOCKED, BUDGET_EXHAUSTED }

  public static Resolution resolve(
      List<AABB> hulls, PortalEndpoint portal, Function<AABB, List<AABB>> obstacles) {
    var bounds = hulls.stream().reduce(AABB::minmax).orElseThrow();
    var normal = portal.normal();
    var enclosing = collisionBoxes(bounds, hulls.size(), obstacles);
    if (enclosing == null) return Failure.BUDGET_EXHAUSTED;
    double distance = 0;
    for (var solid : enclosing)
      for (var hull : hulls)
        if (hull.intersects(solid))
          distance = Math.max(distance, exitDistance(configurationSpace(hull, solid), normal));
    if (distance == 0) return new Displacement(Vec3.ZERO);
    var outward = normal.scale(distance + PortalAperture.PLANE_EPSILON);
    var outwardSolids = collisionBoxes(bounds.expandTowards(outward), hulls.size(), obstacles);
    if (outwardSolids == null) return Failure.BUDGET_EXHAUSTED;
    if (collisionRegions(hulls, outwardSolids).blockingPlanes(outward).isEmpty()) return new Displacement(outward);

    // Search translations on the open side within reach of the clipped body and the aperture.
    double reach = portal.height() + Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
    var solids = collisionBoxes(bounds.inflate(reach), hulls.size(), obstacles);
    if (solids == null) return Failure.BUDGET_EXHAUSTED;
    var regions = collisionRegions(hulls, solids);
    var space = ConvexPolyhedron.box(AABB.ofSize(Vec3.ZERO, reach * 2, reach * 2, reach * 2))
        .clip(new ConvexPolyhedron.Plane(normal.scale(-1), 0));
    var pending = new PriorityQueue<Candidate>(Comparator.comparingDouble(candidate -> candidate.shift.lengthSqr()));
    pending.add(new Candidate(space, Vec3.ZERO));
    int splits = 0;
    boolean exhausted = false;
    while (!pending.isEmpty()) {
      var candidate = pending.remove();
      var blocker = regions.blockingPlanes(candidate.shift);
      if (blocker.isEmpty()) return new Displacement(candidate.shift);
      var remainder = candidate.space;
      for (var plane : blocker) {
        if (splits == MAX_SEARCH_SPLITS || remainder.planes().size() == MAX_REGION_PLANES) {
          exhausted = true;
          break;
        }
        splits++;
        var outside = new ConvexPolyhedron.Plane(plane.normal().scale(-1),
            -plane.offset() - PortalAperture.PLANE_EPSILON);
        var piece = remainder.clip(outside);
        piece.closestPoint(Vec3.ZERO).ifPresent(point -> pending.add(new Candidate(piece, point)));
        remainder = remainder.clip(plane);
        if (remainder.vertices().isEmpty()) break;
      }
    }
    return exhausted ? Failure.BUDGET_EXHAUSTED : Failure.BLOCKED;
  }

  private static @Nullable List<AABB> collisionBoxes(
      AABB query, int hullCount, Function<AABB, List<AABB>> obstacles) {
    double blocks = (Math.ceil(query.getXsize()) + 3)
        * (Math.ceil(query.getYsize()) + 3) * (Math.ceil(query.getZsize()) + 3);
    if (!(blocks <= MAX_QUERY_BLOCKS)) return null;
    var boxes = obstacles.apply(query);
    return (long) hullCount * boxes.size() <= MAX_COLLISION_PAIRS ? boxes : null;
  }

  private record Candidate(ConvexPolyhedron space, Vec3 shift) {}

  // Translations for which this hull overlaps the solid, in coordinates relative to its current pose.
  private static AABB configurationSpace(AABB hull, AABB solid) {
    return new AABB(solid.minX - hull.maxX, solid.minY - hull.maxY, solid.minZ - hull.maxZ,
        solid.maxX - hull.minX, solid.maxY - hull.minY, solid.maxZ - hull.minZ);
  }

  private static double exitDistance(AABB overlap, Vec3 direction) {
    double exit = Double.POSITIVE_INFINITY;
    for (var axis : Direction.Axis.values()) {
      double speed = direction.get(axis);
      if (speed > 0) exit = Math.min(exit, overlap.max(axis) / speed);
      if (speed < 0) exit = Math.min(exit, overlap.min(axis) / speed);
    }
    return exit;
  }

  private static CollisionRegions collisionRegions(List<AABB> hulls, List<AABB> solids) {
    var embedded = new ArrayList<AABB>();
    var clear = new ArrayList<AABB>();
    for (var hull : hulls) {
      for (var solid : solids) {
        var volumes = hull.intersects(solid) ? embedded : clear;
        volumes.add(configurationSpace(hull, solid));
      }
    }
    return new CollisionRegions(mergeBoxes(embedded), mergeBoxes(clear));
  }

  // A continuous surface can be one obstacle even when it came from many block shapes.
  private static List<AABB> mergeBoxes(List<AABB> boxes) {
    if (boxes.size() < 2) return boxes;
    var axes = Direction.Axis.values();
    for (int i = 0; i < axes.length; i++) {
      var along = axes[i];
      var first = axes[(i + 1) % axes.length];
      var second = axes[(i + 2) % axes.length];
      boxes.sort(Comparator.<AABB>comparingDouble(box -> box.min(first))
          .thenComparingDouble(box -> box.max(first))
          .thenComparingDouble(box -> box.min(second))
          .thenComparingDouble(box -> box.max(second))
          .thenComparingDouble(box -> box.min(along)));
      var merged = new ArrayList<AABB>();
      for (var box : boxes) {
        var last = merged.isEmpty() ? null : merged.getLast();
        if (last != null && sameExtent(last, box, first) && sameExtent(last, box, second)
            && box.min(along) < last.max(along) - 2 * SWEEP_INSET) {
          merged.set(merged.size() - 1, last.minmax(box));
        } else merged.add(box);
      }
      boxes = merged;
    }
    return boxes;
  }

  private static boolean sameExtent(AABB first, AABB second, Direction.Axis axis) {
    return first.min(axis) == second.min(axis) && first.max(axis) == second.max(axis);
  }

  private record CollisionRegions(List<AABB> embedded, List<AABB> clear) {
    List<ConvexPolyhedron.Plane> blockingPlanes(Vec3 shift) {
      for (var box : embedded)
        if (inside(box, shift)) return ConvexPolyhedron.box(box).planes();
      for (var box : clear)
        if (inside(box, shift) || box.deflate(SWEEP_INSET).clip(Vec3.ZERO, shift).isPresent())
          return ConvexPolyhedron.box(box).shadowFrom(Vec3.ZERO);
      return List.of();
    }

    private static boolean inside(AABB box, Vec3 point) {
      return box.intersects(point.x, point.y, point.z, point.x, point.y, point.z);
    }
  }
}
