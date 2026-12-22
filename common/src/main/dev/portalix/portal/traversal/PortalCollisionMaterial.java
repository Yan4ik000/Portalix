package dev.portalix.portal.traversal;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.geometry.ConvexPolyhedron;
import dev.portalix.portal.geometry.ConvexPolyhedron.Plane;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalCollisionOpening;
import dev.portalix.portal.geometry.PortalTransform;
import java.util.List;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class PortalCollisionMaterial {
  private PortalCollisionMaterial() {}

  static void collect(
      PortalLink link, List<Plane> opening, List<AABB> local, List<AABB> remote,
      List<ConvexPolyhedron> obstacles, List<ConvexPolyhedron> floorMaterial) {
    var entrance = link.entrance().endpoint();
    boolean aligned = aligned(entrance);
    if (entrance.normal().y == 1) {
      floor(entrance, local, obstacles, floorMaterial);
    } else {
      for (var box : local) {
        if (aligned && stable(box, opening)) cutBox(box, opening, obstacles, false);
        else obstacles.addAll(PortalCollisionOpening.subtract(ConvexPolyhedron.box(box), opening));
      }
    }

    if (remote.isEmpty()) return;
    var inverse = link.transform().inverse();
    boolean mapsBoxes = aligned && aligned(link.exit().endpoint());
    for (var box : remote) {
      if (mapsBoxes) {
        var transformed = transformBox(box, inverse);
        if (transformed != null && stable(transformed, opening)) {
          cutBox(transformed, opening, obstacles, true);
          continue;
        }
      }
      var solid = ConvexPolyhedron.box(box).transform(inverse);
      for (var plane : opening) solid = solid.clip(plane);
      if (!solid.isEmpty()) obstacles.add(solid);
    }
  }

  private static @Nullable AABB transformBox(AABB box, PortalTransform transform) {
    // A signed permutation takes opposite corners to opposite corners. After a
    // long translation, transformed face offsets can round differently from
    // the vertices. Only use one representation if they agree exactly.
    var low = new Vec3(box.minX, box.minY, box.minZ);
    var high = new Vec3(box.maxX, box.maxY, box.maxZ);
    var first = transform.point(low);
    var last = transform.point(high);
    var origin = box.getCenter();
    var mapped = transform.point(origin);
    if (!first.equals(mapped.add(transform.vector(low.subtract(origin))))
        || !last.equals(mapped.add(transform.vector(high.subtract(origin))))) return null;
    return new AABB(first, last);
  }

  private static void floor(
      PortalEndpoint entrance, List<AABB> local,
      List<ConvexPolyhedron> obstacles, List<ConvexPolyhedron> floorMaterial) {
    if (local.isEmpty()) return;
    var normal = entrance.normal();
    var top = Plane.through(normal, entrance.center());
    var bottom = Plane.through(normal, entrance.center().subtract(normal.scale(PortalAperture.CAVITY_DEPTH)));
    for (var box : local) {
      if (axial(normal) && stable(box, top) && stable(box, bottom)) {
        add(obstacles, half(box, Axis.Y, top.offset(), false));
        add(obstacles, half(box, Axis.Y, bottom.offset(), true));
        var below = half(box, Axis.Y, top.offset(), true);
        if (below != null) add(floorMaterial, half(below, Axis.Y, bottom.offset(), false));
      } else {
        var solid = ConvexPolyhedron.box(box);
        var front = solid.clip(top.opposite());
        if (!front.isEmpty()) obstacles.add(front);
        var behind = solid.clip(top);
        var deep = behind.clip(bottom);
        if (!deep.isEmpty()) obstacles.add(deep);
        var cavity = behind.clip(bottom.opposite());
        if (!cavity.isEmpty()) floorMaterial.add(cavity);
      }
    }
  }

  private static boolean aligned(PortalEndpoint portal) {
    return axial(portal.normal()) && axial(portal.up());
  }

  private static boolean axial(Vec3 v) {
    return v.x == 0 && v.y == 0 || v.y == 0 && v.z == 0 || v.x == 0 && v.z == 0;
  }

  private static Axis axis(Vec3 normal) {
    return normal.x != 0 ? Axis.X : normal.y != 0 ? Axis.Y : Axis.Z;
  }

  // Keep the convex clipper's vertex tolerance for nearly coincident faces.
  private static boolean stable(AABB box, List<Plane> planes) {
    for (var plane : planes) if (!stable(box, plane)) return false;
    return true;
  }

  private static boolean stable(AABB box, Plane plane) {
    var axis = axis(plane.normal());
    double cut = plane.offset() * plane.normal().get(axis);
    double tolerance = plane.tolerance();
    double a = box.min(axis), b = box.max(axis);
    return b - a > tolerance && (cut == a || Math.abs(cut - a) > tolerance)
        && (cut == b || Math.abs(cut - b) > tolerance);
  }

  // Split in the same order as convex subtraction so step heights and escape
  // normals at seams are unchanged. Only retained pieces need a polyhedron.
  private static void cutBox(
      AABB box, List<Plane> planes, List<ConvexPolyhedron> result, boolean keepInside) {
    for (var plane : planes) {
      var axis = axis(plane.normal());
      double sign = plane.normal().get(axis);
      double cut = plane.offset() * sign;
      if (!keepInside) add(result, half(box, axis, cut, sign < 0));
      box = half(box, axis, cut, sign > 0);
      if (box == null) return;
    }
    if (keepInside) add(result, box);
  }

  private static @Nullable AABB half(AABB box, Axis axis, double cut, boolean lower) {
    if (cut <= box.min(axis)) return lower ? null : box;
    if (cut >= box.max(axis)) return lower ? box : null;
    return switch (axis) {
      case X -> lower ? box.setMaxX(cut) : box.setMinX(cut);
      case Y -> lower ? box.setMaxY(cut) : box.setMinY(cut);
      case Z -> lower ? box.setMaxZ(cut) : box.setMinZ(cut);
    };
  }

  private static void add(List<ConvexPolyhedron> result, @Nullable AABB box) {
    if (box == null) return;
    var solid = ConvexPolyhedron.box(box);
    if (!solid.isEmpty()) result.add(solid);
  }
}
