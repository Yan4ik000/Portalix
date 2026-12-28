package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.query.PortalInteractionPath;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CarryAnchor {
  public static final double MAX_HOLDER_DISTANCE = 5.0;
  public static final double DISTANCE = 2.125;
  public static final double SWEEP_MARGIN = 0.01;

  private CarryAnchor() {}

  public static Vec3 holdPosition(Vec3 eye, Vec3 look) {
    return eye.add(look.scale(DISTANCE));
  }

  private static Vec3 playerHoldPosition(PortalEyePose.Pose eye) {
    Vec3 target = holdPosition(eye.position(), eye.forward());
    for (var link : eye.eyePath().reversed()) target = link.transform().inverse().point(target);
    return target;
  }

  public static List<PortalLink> resolveRoute(Entity entity, List<PortalLinkId> references) {
    if (references.isEmpty()) return List.of();
    var links = new ArrayList<PortalLink>(references.size());
    for (var reference : references) {
      var link = PortalTopology.resolve(entity.level(), reference);
      if (link == null) return null;
      links.add(link);
    }
    return links;
  }

  public static HoldTarget holdTarget(Player player) {
    return holdTarget(player, 1);
  }

  public static HoldTarget holdTarget(Player player, float partial) {
    var eye = PortalEyePose.sample(player, partial);
    // The binding already starts in the holder's post-crossing space, even for
    // frames in which the camera has not reached the portal plane yet.
    var rewind = EntityPortalState.of(player).cameraHistory().rewind(player.tickCount - 1 + partial);
    if (!rewind.isEmpty()) {
      var path = new ArrayList<>(rewind);
      path.addAll(eye.eyePath());
      eye = new PortalEyePose.Pose(eye.position(), eye.forward(), path);
    }
    Vec3 desired = playerHoldPosition(eye);
    if (PortalTopology.links(player.level()).isEmpty()) return new HoldTarget(eye, desired, List.of());
    var aim =
        PortalRaycast.cast(
            player, eye.position(), eye.forward().scale(DISTANCE),
            (from, to) -> BlockHitResult.miss(to, Direction.NORTH, BlockPos.containing(to)));
    var travel = new ArrayList<>(eye.eyePath());
    travel.addAll(aim.links());
    return new HoldTarget(eye, desired, PortalRoutes.simplify(travel));
  }

  public record Goal(Vec3 aim, Vec3 point, @Nullable PortalLink crossing) {}

  public record HoldTarget(PortalEyePose.Pose eye, Vec3 desired, List<PortalLink> travel) {
    public @Nullable List<PortalLink> reachableRoute(Player holder, Entity entity, List<PortalLink> route) {
      var bounds = entity.getBoundingBox();
      var fromEye = route;
      for (var link : eye.eyePath()) fromEye = PortalRoutes.afterCrossing(fromEye, link);
      double distance = PortalRoutes.distance(eye.position(), bounds.getCenter(), fromEye);
      // Keep an intentional reach through the opening even if its exit is close by.
      if (!route.isEmpty() && eye.eyePath().isEmpty()
          && (distance > MAX_HOLDER_DISTANCE || !PortalRoutes.matches(route, travel))) {
        double direct = eye.position().distanceTo(bounds.getCenter());
        // The jamb can hide the center while the exposed side is already within reach.
        if (direct <= MAX_HOLDER_DISTANCE && direct < distance
            && PortalInteractionPath.visibleDirectly(holder, eye.position(), bounds, MAX_HOLDER_DISTANCE))
          return List.of();
      }
      // When the center crosses back, the binding becomes direct even though
      // part of the block may still be within reach on the exit side.
      if (route.isEmpty() && travel.isEmpty() && eye.eyePath().isEmpty() && entity instanceof CarriedBlock) {
        var link = PortalEntityCollisions.intersectingPortal(entity, bounds, Vec3.ZERO);
        if (link != null) {
          var exit = link.exit().endpoint();
          var through = List.of(link.inverse());
          double viaExit = PortalRoutes.distance(eye.position(), bounds.getCenter(), through);
          if (viaExit < distance && viaExit <= MAX_HOLDER_DISTANCE
              && PortalAperture.signedDistance(exit, eye.position()) > 0
              && PortalAperture.signedDistance(exit, desired) > 0
              && PortalInteractionPath.visibleAtExit(holder, eye.position(), bounds, link, MAX_HOLDER_DISTANCE))
            return through;
        }
      }
      return distance <= MAX_HOLDER_DISTANCE ? route : null;
    }

    public Goal goal(Entity entity, List<PortalLink> route, AABB hull) {
      Vec3 local = desired;
      for (var link : route) local = link.transform().point(local);
      if (route.isEmpty() && travel.isEmpty()) return new Goal(local, local, null);
      var path = new ArrayList<PortalLink>(route.size() + travel.size());
      for (var link : route.reversed()) path.add(link.inverse());
      path.addAll(travel);
      var simplified = PortalRoutes.simplify(path);
      if (simplified.isEmpty()) return new Goal(local, local, null);
      var link = simplified.getFirst();
      var entrance = link.entrance().endpoint();
      var exit = link.exit().endpoint();
      var transform = link.transform();
      var center = hull.getCenter();
      Vec3 seam = PortalAperture.shortestPathPoint(entrance, center, local);
      var exitHull = PortalPassengerGroup.exitHull(entity, link, hull);
      var fitted = PortalPassengerGroup.fitHull(entity, entrance, hull, seam)
          .flatMap(point -> PortalPassengerGroup.fitHull(entity, exit, exitHull, transform.point(point)))
          .map(transform::inversePoint);
      if (fitted.isEmpty()) {
        double depth = PortalAperture.supportRadius(hull, entrance.normal());
        return new Goal(local, seam.add(entrance.normal().scale(depth + SWEEP_MARGIN)), null);
      }
      // Around a thin wall the hold point can be closer on the exit side
      // before the holder can see the body directly. Keep its depth through
      // the opening instead of dragging it back through the rim.
      double depth = PortalAperture.signedDistance(entrance, local);
      if (travel.isEmpty() && depth > 0 && center.distanceTo(desired) < center.distanceTo(seam) + seam.distanceTo(local))
        return new Goal(local, fitted.get().add(entrance.normal().scale(depth)), null);
      return new Goal(local, fitted.get().subtract(entrance.normal().scale(SWEEP_MARGIN)), link);
    }
  }

  public static float routeYaw(Player player, List<PortalLink> route) {
    // At a vertical exit the look vector alone has no horizontal heading.
    float yaw = player.getYRot();
    if (route.isEmpty()) return yaw;
    var angles = new PortalLookAngles(yaw, player.getXRot());
    for (var link : route)
      angles = PortalLookAngles.transform(link.transform(), angles.yaw(), angles.pitch());
    return angles.yaw();
  }

  public static Vec3 routeLookDirection(Player player, List<PortalLink> route) {
    var eye = PortalEyePose.sample(player);
    Vec3 look = eye.forward();
    for (var link : eye.eyePath().reversed()) look = link.transform().inverse().vector(look);
    for (var link : route) look = link.transform().vector(look);
    return look;
  }
}
