package dev.portalix.portal.placement;

import static dev.portalix.portal.placement.PortalSurface.EPSILON;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.Vectors;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Nudges a requested portal placement away from overlapping portals and missing wall support
 * while staying within {@link PortalSurface#MAX_BUMP_DISTANCE_SQUARED}.
 */
final class PortalPlacementSolver {
  // Fine placement grid subdividing the standard 1x2 aperture into 64x112 discrete cells.
  private static final int GRID_CELLS_X = 64;
  private static final int GRID_CELLS_Y = 112;
  private static final int MAX_ITERATIONS = 5;
  private static final double GRID_STEP_X = PortalSurface.WIDTH / GRID_CELLS_X;
  private static final double GRID_STEP_Y = PortalSurface.HEIGHT / GRID_CELLS_Y;

  private record Constraint(Vec3 normal, double distance) {
    double violation(Vec3 point) {
      return distance - normal.dot(point);
    }
  }

  private PortalPlacementSolver() {}

  static Optional<PortalEndpoint> findPlacement(
      PortalEndpoint desired, List<PortalEndpoint> occupied, Predicate<BlockPos> surface) {
    var result = findOrientedPlacement(desired, occupied, surface);
    if (result.isPresent() || Math.abs(desired.normal().y) < 1 - EPSILON) return result;

    var axes = new ArrayList<Vec3>(2);
    axes.add(new Vec3(desired.up().x < 0 ? -1 : 1, 0, 0));
    axes.add(new Vec3(0, 0, desired.up().z < 0 ? -1 : 1));
    axes.sort(Comparator.comparingDouble((Vec3 up) -> up.dot(desired.up())).reversed());
    for (Vec3 up : axes) {
      if (up.distanceToSqr(desired.up()) <= EPSILON * EPSILON) continue;
      var aligned =
          new PortalEndpoint(
              desired.dimension(),
              desired.center(),
              desired.normal(),
              up,
              desired.width(),
              desired.height());
      result = findOrientedPlacement(aligned, occupied, surface);
      if (result.isPresent()) return result;
    }
    return Optional.empty();
  }

  private static Optional<PortalEndpoint> findOrientedPlacement(
      PortalEndpoint desired, List<PortalEndpoint> occupied, Predicate<BlockPos> surface) {
    List<PortalRectangle> portals =
        occupied.stream()
            .filter(p -> PortalSurface.coplanar(desired, p))
            .map(PortalRectangle::of)
            .toList();
    PortalRectangle shape = PortalRectangle.of(desired);
    Vec3 center = separate(shape, portals);
    for (int depth = 0; depth <= MAX_ITERATIONS; depth++) {
      if (center.distanceToSqr(desired.center()) > PortalSurface.MAX_BUMP_DISTANCE_SQUARED + EPSILON
          || !hasBackingBlock(center, desired.normal(), surface)) return Optional.empty();
      PortalRectangle rectangle = shape.at(center);
      List<Constraint> constraints = new ArrayList<>(4);
      int blockedCorners = 0;

      for (int y : new int[] {1, -1}) {
        for (int x : new int[] {1, -1}) {
          // Test slightly inset from the outer corner first so grazing contacts register before edges clip.
          Vec3 corner =
              center
                  .add(shape.right().scale(x * (shape.halfWidth() - 2 * GRID_STEP_X)))
                  .add(shape.up().scale(y * (shape.halfHeight() - 2 * GRID_STEP_Y)));
          var contact = trace(center, corner, desired.normal(), portals, surface);

          if (contact == null)
            contact =
                trace(
                    center,
                    center
                        .add(shape.right().scale(x * shape.halfWidth()))
                        .add(shape.up().scale(y * shape.halfHeight())),
                    desired.normal(),
                    portals,
                    surface);
          if (contact != null) {
            blockedCorners++;
            constraints.add(
                new Constraint(
                    contact.normal(),
                    contact.point().subtract(center).dot(contact.normal())
                        + shape.extent(contact.normal())));
          }
        }
      }
      if (blockedCorners == 0) {
        if (PortalSurface.blocks(rectangle, desired.normal()).stream()
                .anyMatch(p -> !surface.test(p))
            || portals.stream().anyMatch(rectangle::overlaps)) return Optional.empty();
        return Optional.of(
            new PortalEndpoint(
                desired.dimension(),
                center,
                desired.normal(),
                desired.up(),
                desired.width(),
                desired.height()));
      }
      Vec3 shift = minimumDisplacement(constraints);
      if (shift == null) {
        if (blockedCorners == 4) return Optional.empty();

        // Opposed contacts (e.g. a narrow alcove) cannot be resolved along either normal;
        // try sliding sideways along the wall tangent toward the open side instead.
        Constraint opposed = null;
        for (int i = 0; i < constraints.size() && opposed == null; i++) {
          for (int j = i + 1; j < constraints.size(); j++) {
            if (constraints.get(i).normal.dot(constraints.get(j).normal) < -.9) {
              opposed = constraints.get(i);
              break;
            }
          }
        }
        if (opposed == null) return Optional.empty();
        Vec3 tangent = opposed.normal.cross(desired.normal()).normalize();
        boolean positive =
            trace(
                    center,
                    center.add(tangent.scale(desired.width())),
                    desired.normal(),
                    portals,
                    surface)
                == null;
        boolean negative =
            trace(
                    center,
                    center.subtract(tangent.scale(desired.width())),
                    desired.normal(),
                    portals,
                    surface)
                == null;
        if (!positive && !negative) return Optional.empty();
        shift = tangent.scale(positive && !negative ? shape.halfWidth() : -shape.halfWidth());
      }
      if (shift.lengthSqr() <= EPSILON * EPSILON) return Optional.empty();
      center = center.add(shift);
    }
    return Optional.empty();
  }

  private static Vec3 separate(PortalRectangle shape, List<PortalRectangle> portals) {
    Vec3 center = shape.center();
    for (PortalRectangle other : portals) {
      Vec3 delta = center.subtract(other.center());
      float dx = (float) (delta.dot(shape.right()) / GRID_STEP_X);
      float dy = (float) (delta.dot(shape.up()) / GRID_STEP_Y);
      float distance = Math.abs(dx);
      // Prefer shifting left when centers nearly align (within one grid cell).
      float direction = distance < 1 ? -1 : Math.copySign(1.0F, dx);
      if (Math.abs(shape.up().dot(other.up())) > 1 - EPSILON) {
        if (distance < GRID_CELLS_X && Math.abs(dy) < GRID_CELLS_Y) {
          float next = dx + direction * (GRID_CELLS_X - distance + 1);
          center = center.add(shape.right().scale(next * GRID_STEP_X - delta.dot(shape.right())));
        }
      } else if (shape.at(center).overlaps(other)) {
        Vec3 movement = shape.right().scale(Math.signum(direction));
        double exit = Double.POSITIVE_INFINITY;
        for (Vec3 axis : shape.axes(other)) {
          double speed = movement.dot(axis);
          if (Math.abs(speed) < EPSILON) continue;
          double reach = shape.extent(axis) + other.extent(axis);
          exit =
              Math.min(exit, (reach - Math.copySign(1, speed) * delta.dot(axis)) / Math.abs(speed));
        }
        center = center.add(movement.scale(exit + GRID_STEP_X));
      }
    }
    return center;
  }

  /** Finds the shortest displacement satisfying all contact half-space constraints, or null if infeasible. */
  private static Vec3 minimumDisplacement(List<Constraint> constraints) {
    Vec3 best = null;
    for (int i = 0; i < constraints.size(); i++) {
      Constraint a = constraints.get(i);
      Vec3 candidate = a.normal.scale(a.distance);
      if (satisfies(candidate, constraints)
          && (best == null || candidate.lengthSqr() < best.lengthSqr())) best = candidate;
      for (int j = i + 1; j < constraints.size(); j++) {
        Constraint b = constraints.get(j);
        double cosine = a.normal.dot(b.normal), determinant = 1 - cosine * cosine;
        if (determinant < EPSILON) continue;
        candidate =
            a.normal
                .scale((a.distance - cosine * b.distance) / determinant)
                .add(b.normal.scale((b.distance - cosine * a.distance) / determinant));
        if (satisfies(candidate, constraints)
            && (best == null || candidate.lengthSqr() < best.lengthSqr())) best = candidate;
      }
    }
    return best;
  }

  private static boolean satisfies(Vec3 point, List<Constraint> constraints) {
    return constraints.stream().allMatch(c -> c.violation(point) <= EPSILON);
  }

  private static boolean hasBackingBlock(Vec3 center, Vec3 normal, Predicate<BlockPos> surface) {
    Vec3 backing = center.subtract(normal.scale(.5));

    for (BlockPos block :
        BlockPos.betweenClosed(
            BlockPos.containing(backing.add(-EPSILON, -EPSILON, -EPSILON)),
            BlockPos.containing(backing.add(EPSILON, EPSILON, EPSILON)))) {
      if (surface.test(block)) return true;
    }
    return false;
  }

  private static PortalRectangle.Contact trace(
      Vec3 start,
      Vec3 end,
      Vec3 normal,
      List<PortalRectangle> portals,
      Predicate<BlockPos> surface) {
    PortalRectangle.Contact first = null;
    Vec3 a = start.subtract(normal.scale(.5)), b = end.subtract(normal.scale(.5));
    BlockPos min =
        BlockPos.containing(
            Math.min(a.x, b.x) - EPSILON,
            Math.min(a.y, b.y) - EPSILON,
            Math.min(a.z, b.z) - EPSILON);
    BlockPos max =
        BlockPos.containing(
            Math.max(a.x, b.x) + EPSILON,
            Math.max(a.y, b.y) + EPSILON,
            Math.max(a.z, b.z) + EPSILON);
    for (BlockPos cell : BlockPos.betweenClosed(min, max)) {
      if (surface.test(cell)) continue;
      var hit =
          PortalSurface.blockFace(cell, normal)
              .traceBoundary(
                  start,
                  end,
                  outward -> surface.test(cell.relative(Vectors.nearestDirection(outward))));
      if (hit != null && (first == null || hit.fraction() < first.fraction())) first = hit;
    }
    for (PortalRectangle portal : portals) {
      var hit = portal.trace(start, end);
      if (hit != null && (first == null || hit.fraction() < first.fraction())) first = hit;
    }
    return first;
  }
}
