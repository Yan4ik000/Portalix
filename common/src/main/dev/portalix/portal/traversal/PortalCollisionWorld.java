package dev.portalix.portal.traversal;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.compat.minecraft.Vectors;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.ConvexPolyhedron;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalCollisionOpening;
import dev.portalix.portal.geometry.PortalEllipse;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalCollisionWorld {
  private static final List<Vec3> WORLD_AXES =
      List.of(Vectors.Y_AXIS, Vectors.X_AXIS, Vectors.Z_AXIS);
  private final List<ConvexPolyhedron> obstacles;
  // A floor or a carried block's ceiling opens only while the body's pivot is inside.
  private record Cavity(PortalEndpoint face, List<ConvexPolyhedron> material) {}
  private final List<Cavity> cavities;
  // Set when the entrance lies in a horizontal plane (floor or ceiling).
  private final PortalEndpoint horizontalPlanePortal;

  private PortalCollisionWorld(
      List<ConvexPolyhedron> obstacles,
      List<Cavity> cavities,
      PortalEndpoint horizontalPlanePortal) {
    this.obstacles = List.copyOf(obstacles);
    this.cavities = List.copyOf(cavities);
    this.horizontalPlanePortal = horizontalPlanePortal;
  }

  public static PortalCollisionWorld query(Entity entity, PortalLink link, AABB query) {
    return query(entity, link, query, entity.getBoundingBox().getCenter());
  }

  public static PortalCollisionWorld query(Entity entity, PortalLink link, AABB query, Vec3 pivot) {
    var opening = PortalTopology.collisionOpening(entity.level(), link.entrance().endpoint());
    var local = WorldCollisionShapes.solidBoxes(entity, query);
    var localBorder = WorldCollisionShapes.borderBoxes(entity.level().getWorldBorder(), query);
    var remote = WorldCollisionShapes.boxes(entity, link.transform().bounds(query));
    boolean carried = entity instanceof CarriedBlock;
    var entrance = link.entrance().endpoint();
    var obstacles = new ArrayList<ConvexPolyhedron>();
    var cavities = new ArrayList<Cavity>();
    if (carried) {
      // The leading end may enter another portal before the trailing end clears this one.
      // Cut both openings from local terrain, but never cut one exit's contents out of the other.
      for (var other : PortalTopology.intersecting(entity.level(), query)) {
        var face = other.entrance().endpoint();
        if (entrance.normal().dot(face.normal()) != -1
            || PortalAperture.signedDistance(entrance, face.center()) <= 0
            || PortalAperture.signedDistance(face, pivot) < -PortalAperture.PLANE_EPSILON
            || !PortalAperture.touches(face, query)
            || !PortalTraversalReadiness.ready(entity, other)) continue;
        var second = PortalTopology.collisionOpening(entity.level(), face);
        var cut = new ArrayList<ConvexPolyhedron>();
        if (face.normal().y != 0) {
          if (!PortalAperture.containsPassage(face, pivot)) continue;
          var material = new ArrayList<ConvexPolyhedron>();
          PortalCollisionMaterial.horizontal(face, local, cut, material);
          cavities.add(new Cavity(face, material));
        } else {
          PortalCollisionMaterial.local(face, second.planes(), local, cut);
          obstacles.addAll(second.boundary());
        }
        // Wall frames and the top and bottom of a horizontal cavity are axis-aligned.
        local = cut.stream().map(ConvexPolyhedron::bounds).toList();
        PortalCollisionMaterial.remote(other, second.planes(),
            WorldCollisionShapes.boxes(entity, other.transform().bounds(query)), obstacles);
      }
    }
    return create(link, local, remote, localBorder, opening.boundary(), opening.planes(), carried, obstacles, cavities);
  }

  public static @Nullable Boolean canFallAtLeast(Entity entity, double x, double z, double depth) {
    if (PortalTopology.links(entity.level()).isEmpty()) return null;
    var body = entity.getBoundingBox();
    var query = body.expandTowards(x, -depth - 1e-7, z);
    var link = PortalEntityCollisions.intersectingPortal(entity, query, Vec3.ZERO);
    if (link == null) return null;
    return !queryGroundSupport(entity, link, query, body, depth).supports(new Vec3(x, 0, z));
  }

  public static PortalGroundSupport queryGroundSupport(
      Entity entity, PortalLink link, AABB query, AABB body, double depth) {
    return query(entity, link, query).groundSupport(body, depth);
  }

  public static Optional<Vec3> fitArrival(Entity entity, PortalLink exitLink, List<AABB> hulls) {
    var bounds = PortalPassengerGroup.bounds(hulls);
    var floor = exitLink.entrance().endpoint();
    var center = bounds.getCenter();
    var inset = floor.normal().y == 1
        ? PortalAperture.fitInsideFace(floor, bounds, center).orElse(center).subtract(center)
        : Vec3.ZERO;
    var scene = query(entity, exitLink, bounds.expandTowards(inset), center);
    if (hulls.stream().noneMatch(scene::intersects)) return Optional.of(Vec3.ZERO);
    if (inset.lengthSqr() == 0) return Optional.empty();

    // At a recessed rim, approach the requested offset from inside the opening.
    var inside = hulls.stream().map(box -> box.move(inset)).toList();
    if (inside.stream().anyMatch(scene::intersects)) return Optional.empty();
    var shift = inset.add(scene.collide(inside, inset.scale(-1)));
    return hulls.stream().anyMatch(box -> scene.intersects(box.move(shift)))
        ? Optional.empty() : Optional.of(shift);
  }

  public PortalCollisionWorld blockCrossing(PortalEndpoint portal, AABB hull, AABB query) {
    Vec3 boundary =
        portal
            .center()
            .subtract(portal.normal().scale(PortalAperture.supportRadius(hull, portal.normal())));
    var barrier =
        ConvexPolyhedron.box(
                query.expandTowards(
                    portal
                        .normal()
                        .scale(-2 * PortalAperture.supportRadius(hull, portal.normal()))))
            .clip(ConvexPolyhedron.Plane.through(portal.normal(), boundary));
    var blocked = new ArrayList<>(obstacles);
    if (!barrier.isEmpty()) blocked.add(barrier);
    return new PortalCollisionWorld(blocked, cavities, horizontalPlanePortal);
  }

  public static PortalCollisionWorld material(
      PortalLink link, List<AABB> local, List<AABB> remote) {
    return material(link, local, remote, List.of());
  }

  public static PortalCollisionWorld material(
      PortalLink link, List<AABB> local, List<AABB> remote, List<AABB> localBorder) {
    var entrance = link.entrance().endpoint();
    var planes = !remote.isEmpty() || entrance.normal().y != 1 && !local.isEmpty()
        ? PortalCollisionOpening.planes(entrance)
        : List.<ConvexPolyhedron.Plane>of();
    return create(link, local, remote, localBorder, List.of(), planes, false, new ArrayList<>(), new ArrayList<>());
  }

  public static PortalCollisionWorld solid(List<AABB> boxes) {
    return new PortalCollisionWorld(
        boxes.stream().map(ConvexPolyhedron::box).toList(), List.of(), null);
  }

  private static PortalCollisionWorld create(
      PortalLink link, List<AABB> local, List<AABB> remote, List<AABB> localBorder,
      List<ConvexPolyhedron> boundary,
      List<ConvexPolyhedron.Plane> openingPlanes, boolean carried, List<ConvexPolyhedron> obstacles,
      List<Cavity> cavities) {
    var entrance = link.entrance().endpoint();
    for (var box : localBorder) obstacles.add(ConvexPolyhedron.box(box));
    if (entrance.normal().y == 1 || carried && entrance.normal().y == -1) {
      var cavity = new ArrayList<ConvexPolyhedron>();
      PortalCollisionMaterial.horizontal(entrance, local, obstacles, cavity);
      cavities.add(new Cavity(entrance, cavity));
    } else {
      obstacles.addAll(boundary);
      PortalCollisionMaterial.local(entrance, openingPlanes, local, obstacles);
    }
    PortalCollisionMaterial.remote(link, openingPlanes, remote, obstacles);
    boolean horizontal = entrance.normal().x == 0 && entrance.normal().z == 0;
    return new PortalCollisionWorld(obstacles, cavities, horizontal ? entrance : null);
  }

  private boolean isFloor() {
    return horizontalPlanePortal != null && horizontalPlanePortal.normal().y == 1;
  }

  private List<Vec3> movementAxes(List<AABB> hulls, double vertical, Vec3 movement) {
    var axes = WORLD_AXES;
    if (horizontalPlanePortal != null) {
      double plane = horizontalPlanePortal.center().y;
      for (var box : hulls) {
        double clearance = isFloor() ? box.minY + vertical - plane : plane - (box.maxY + vertical);
        if (clearance < -PortalAperture.PLANE_EPSILON) {
          axes = List.of(WORLD_AXES.getFirst(), horizontalPlanePortal.right(), horizontalPlanePortal.up());
          break;
        }
      }
    }
    return Math.abs(movement.dot(axes.get(1))) < Math.abs(movement.dot(axes.get(2)))
        ? List.of(axes.get(0), axes.get(2), axes.get(1))
        : axes;
  }

  public List<Vec3> path(AABB box, Vec3 movement) {
    var points = new ArrayList<Vec3>(4);
    resolve(List.of(box), movement, null, points);
    return List.copyOf(points);
  }

  private Vec3 collide(List<AABB> hulls, Vec3 movement) {
    return resolve(hulls, movement, null, null).movement();
  }

  public Optional<Passage> crossing(List<AABB> hulls, Vec3 movement, PortalEndpoint portal) {
    return crossing(hulls, movement, portal, 0, false);
  }

  Optional<Passage> crossing(
      List<AABB> hulls, Vec3 movement, PortalEndpoint portal, double maxStep, boolean onGround) {
    Vec3 anchor = hulls.getFirst().getCenter();
    var candidate = PortalAperture.crossing(portal, anchor, movement);
    if (candidate.isPresent()) {
      var at = candidate.orElseThrow();
      Vec3 prefix = movement.scale(at.fraction());
      Vec3 actual = collide(hulls, prefix);
      Vec3 reached = anchor.add(actual);
      double distance = PortalAperture.signedDistance(portal, reached);
      if (actual.distanceToSqr(prefix) <= 1e-18
          && Math.abs(distance) <= PortalAperture.PLANE_EPSILON
          && PortalAperture.containsPassage(portal, reached))
        return Optional.of(
            new Passage(new PortalAperture.Crossing(at.fraction(), reached, at.remaining()), true));
    }
    var sliding = resolve(hulls, movement, portal, null);
    if (sliding.crossing() != null) return Optional.of(new Passage(sliding.crossing(), false));

    // The step chosen by collide can pass under a lintel even when the jump cannot.
    var step = selectStep(hulls, movement, maxStep, onGround, sliding.movement());
    if (step == null) return Optional.empty();
    var at = resolve(step.hulls(), step.request(), portal, null).crossing();
    if (at == null) return Optional.empty();
    // Replay the original vertical request on the approach so native collision consumes
    // the jump. The step height is local to the entrance and must not become exit motion.
    Vec3 tail = new Vec3(at.remaining().x, 0, at.remaining().z);
    return Optional.of(new Passage(new PortalAperture.Crossing(at.fraction(), at.point(), tail), false));
  }

  public record Passage(PortalAperture.Crossing crossing, boolean straight) {}

  private Resolved resolve(
      List<AABB> hulls, Vec3 movement, @Nullable PortalEndpoint portal, @Nullable List<Vec3> points) {
    Vec3 anchor = hulls.getFirst().getCenter();
    if (points != null) points.add(anchor);
    if (cavities.isEmpty() && clearSweep(hulls, movement)) {
      var crossing =
          portal == null ? null : PortalAperture.crossing(portal, anchor, movement).orElse(null);
      if (points != null) points.add(anchor.add(movement));
      return new Resolved(
          crossing == null ? movement : crossing.point().subtract(anchor),
          crossing);
    }
    Vec3 resolved = Vec3.ZERO, requested = Vec3.ZERO, clipped = Vec3.ZERO;
    var order = WORLD_AXES;
    for (int i = 0; i < order.size(); i++) {
      // Resolve Y first. Until a hull enters the opening, rotating X/Z can send both
      // components into the same block face and prevent sliding along a nearby wall.
      if (i == 1) order = movementAxes(hulls, resolved.y, movement);
      Vec3 axis = order.get(i);
      double distance = movement.dot(axis);
      if (distance == 0) continue;
      Vec3 requestedSegment = axis.scale(distance);
      Vec3 segment = requestedSegment;
      if (i != 0) {
        for (var cavity : cavities) segment = confine(cavity.face, hulls, resolved, segment);
      }
      double fraction = 1;
      for (var box : hulls) {
        var moved = box.move(resolved);
        fraction = clipFraction(moved, segment, obstacles, fraction);
        for (var cavity : cavities) {
          if (!PortalAperture.containsPassage(cavity.face, moved.getCenter()))
            fraction = clipFraction(moved, segment, cavity.material, fraction);
        }
      }
      Vec3 actual = segment.scale(fraction);
      if (portal != null) {
        var crossing = PortalAperture.crossing(portal, anchor.add(resolved), actual);
        if (crossing.isPresent()) {
          var at = crossing.orElseThrow();
          Vec3 prefix = requested.add(actual.scale(at.fraction()));
          double crossingFraction =
              Math.clamp(
                  -PortalAperture.signedDistance(portal, anchor) / movement.dot(portal.normal()),
                  0,
                  1);
          return new Resolved(
              at.point().subtract(anchor),
              new PortalAperture.Crossing(crossingFraction, at.point(), movement.subtract(prefix)));
        }
      }
      requested = requested.add(requestedSegment);
      clipped = clipped.add(requestedSegment.subtract(actual));
      resolved = requested.subtract(clipped);
      if (points != null && fraction > 0) points.add(anchor.add(resolved));
    }
    return new Resolved(movement.subtract(clipped), null);
  }

  private static Vec3 confine(PortalEndpoint face, List<AABB> hulls, Vec3 resolved, Vec3 segment) {
    if (face.normal().y == -1) {
      for (var box : hulls) {
        var center = box.getCenter().add(resolved);
        if (box.maxY + resolved.y > face.center().y + PortalAperture.PLANE_EPSILON
            && PortalAperture.containsPassage(face, center))
          segment = PortalAperture.confine(face, center.add(segment)).subtract(center);
      }
      return segment;
    }
    var ellipse = new PortalEllipse(face, 0);
    var confined = new ArrayList<Vec3>();
    for (var box : hulls) {
      Vec3 center = box.getCenter().add(resolved);
      if (box.minY + resolved.y < face.center().y - PortalAperture.PLANE_EPSILON
          && box.maxY + resolved.y > face.center().y - PortalAperture.CAVITY_DEPTH
          && ellipse.metric(center) <= 1 + 1e-10) {
        confined.add(center);
        Vec3 destination = center.add(segment);
        segment = segment.add(ellipse.project(destination).subtract(destination));
      }
    }
    double permitted = 1;
    for (var center : confined) {
      var interval = ellipse.interval(center, segment);
      if (interval.isPresent())
        permitted = Math.min(permitted, Math.max(0, interval.orElseThrow().leave()));
    }
    return segment.scale(permitted);
  }

  private static double clipFraction(
      AABB hull, Vec3 movement, List<ConvexPolyhedron> obstacles, double limit) {
    for (var obstacle : obstacles) {
      var hit = blockingHit(hull, movement, obstacle);
      if (hit != null) limit = Math.min(limit, hit.fraction());
      if (limit == 0) break;
    }
    return limit;
  }

  private static ConvexPolyhedron.Hit blockingHit(
      AABB hull, Vec3 movement, ConvexPolyhedron obstacle) {
    var hit = obstacle.sweepBox(hull, movement).orElse(null);
    return hit != null && (!hit.startedInside() || movement.dot(hit.normal()) < 0) ? hit : null;
  }

  private boolean clearSweep(List<AABB> hulls, Vec3 movement) {
    for (var box : hulls) {
      for (var obstacle : obstacles)
        if (blockingHit(box, movement, obstacle) != null) return false;
    }
    return true;
  }

  private record Resolved(Vec3 movement, PortalAperture.@Nullable Crossing crossing) {}

  public double sweepFraction(AABB box, Vec3 movement) {
    double fraction = sweepFraction(box, movement, obstacles, 0, 1, true);
    for (var cavity : cavities) {
      if (cavity.face.normal().y == 1 && !cavity.material.isEmpty())
        fraction = sweepFloor(box, movement, cavity, fraction);
    }
    return fraction;
  }

  private static double sweepFloor(AABB box, Vec3 movement, Cavity cavity, double fraction) {
    var cavityMaterial = cavity.material;
    // Intersect the swept interval of all four horizontal corners against the floor ellipse
    // to find the sub-interval where the full footprint lies inside the opening cavity.
    var ellipse = new PortalEllipse(cavity.face, 0);
    double enter = 0, leave = 1;
    for (double x : new double[] {box.minX, box.maxX}) {
      for (double z : new double[] {box.minZ, box.maxZ}) {
        var interval = ellipse.interval(new Vec3(x, box.getCenter().y, z), movement);
        if (interval.isEmpty())
          return Math.min(fraction, sweepFraction(box, movement, cavityMaterial, 0, 1, true));
        enter = Math.max(enter, interval.orElseThrow().enter());
        leave = Math.min(leave, interval.orElseThrow().leave());
      }
    }
    if (enter >= leave)
      return Math.min(fraction, sweepFraction(box, movement, cavityMaterial, 0, 1, true));
    if (enter > 0)
      fraction =
          Math.min(fraction, sweepFraction(box, movement, cavityMaterial, 0, Math.min(1, enter), true));
    // Material outside the opening becomes an obstacle at this boundary, not an overlap to escape.
    if (leave < 1)
      fraction =
          Math.min(fraction, sweepFraction(box, movement, cavityMaterial, Math.max(0, leave), 1, false));
    return fraction;
  }

  private static double sweepFraction(
      AABB box,
      Vec3 movement,
      List<ConvexPolyhedron> material,
      double start,
      double end,
      boolean allowEscape) {
    if (start >= end || material.isEmpty()) return 1;
    var hull = start == 0 ? box : box.move(movement.scale(start));
    var segment = end - start == 1 ? movement : movement.scale(end - start);
    double fraction = 1;
    for (var obstacle : material) {
      var hit = obstacle.sweepBox(hull, segment);
      if (hit.isPresent()
          && (!hit.orElseThrow().startedInside()
              || !allowEscape
              || segment.dot(hit.orElseThrow().normal()) <= 0))
        fraction = Math.min(fraction, start + (end - start) * hit.orElseThrow().fraction());
    }
    return fraction;
  }

  public boolean contains(Vec3 point) {
    if (obstacles.stream().anyMatch(hull -> hull.contains(point))) return true;
    for (var cavity : cavities) {
      if (!PortalAperture.containsPassage(cavity.face, point)
          && cavity.material.stream().anyMatch(hull -> hull.contains(point))) return true;
    }
    return false;
  }

  public boolean intersects(AABB box) {
    if (intersects(box, obstacles)) return true;
    for (var cavity : cavities) {
      if (!PortalAperture.containsPassage(cavity.face, box.getCenter()) && intersects(box, cavity.material))
        return true;
    }
    return false;
  }

  private static boolean intersects(AABB box, List<ConvexPolyhedron> material) {
    for (var obstacle : material)
      if (obstacle.sweepBox(box, Vec3.ZERO).isPresent()) return true;
    return false;
  }

  public PortalGroundSupport groundSupport(AABB body, double depth) {
    var support = new PortalGroundSupport(obstacles, body, depth);
    for (var cavity : cavities) {
      if (cavity.face.normal().y == 1)
        support = support.union(new PortalGroundSupport(cavity.material, body, depth)
            .outsideOpening(cavity.face, body, depth, false));
    }
    return support;
  }

  public Vec3 collide(List<AABB> hulls, Vec3 movement, double maxStep, boolean onGround) {
    Vec3 result = collide(hulls, movement);
    var step = selectStep(hulls, movement, maxStep, onGround, result);
    return step == null ? result : step.movement();
  }

  private record Step(List<AABB> hulls, Vec3 request, Vec3 movement) {}

  private Step selectStep(
      List<AABB> hulls, Vec3 movement, double maxStep, boolean onGround, Vec3 result) {
    AABB box = hulls.getFirst();
    boolean grounded = result.y != movement.y && movement.y < 0;
    if (maxStep <= 0
        || (!grounded && !onGround)
        || (result.x == movement.x && result.z == movement.z)) return null;
    AABB groundedBox = grounded ? box.move(0, result.y, 0) : box;
    var groundedHulls =
        grounded ? hulls.stream().map(hull -> hull.move(0, result.y, 0)).toList() : hulls;
    var heights = new TreeSet<Double>();
    var stepObstacles = new ArrayList<>(obstacles);
    for (var cavity : cavities) stepObstacles.addAll(cavity.material);
    for (var obstacle : stepObstacles)
      for (Vec3 vertex : obstacle.vertices()) {
        double height = vertex.y - groundedBox.minY;
        if (height >= 0 && height <= maxStep && height != result.y) heights.add(height);
      }
    for (double height : heights) {
      Vec3 request = new Vec3(movement.x, height, movement.z);
      Vec3 step = collide(groundedHulls, request);
      if (step.horizontalDistanceSqr() > result.horizontalDistanceSqr())
        return new Step(groundedHulls, request, step.subtract(0, box.minY - groundedBox.minY, 0));
    }
    return null;
  }
}
