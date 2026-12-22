package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.EntityPortalState;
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
    if (PortalTopology.links(player.level()).isEmpty()) return new HoldTarget(desired, List.of());
    var aim =
        PortalRaycast.cast(
            player, eye.position(), eye.forward().scale(DISTANCE),
            (from, to) -> BlockHitResult.miss(to, Direction.NORTH, BlockPos.containing(to)));
    var travel = new ArrayList<>(eye.eyePath());
    travel.addAll(aim.links());
    return new HoldTarget(desired, PortalRoutes.simplify(travel));
  }

  public record Goal(Vec3 aim, Vec3 point, @Nullable PortalLink crossing) {}

  public record HoldTarget(Vec3 desired, List<PortalLink> travel) {
    public Goal goal(List<PortalLink> route, AABB hull) {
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
      Vec3 seam = PortalAperture.shortestPathPoint(entrance, hull.getCenter(), local);
      // The carried body stays upright when the portal rotates its trajectory.
      var fitted = PortalAperture.fitHull(entrance, hull, seam)
          .flatMap(point -> PortalAperture.fitHull(exit, hull, transform.point(point)))
          .map(transform::inversePoint);
      if (fitted.isEmpty()) {
        double depth = PortalAperture.supportRadius(hull, entrance.normal());
        return new Goal(local, seam.add(entrance.normal().scale(depth + SWEEP_MARGIN)), null);
      }
      return new Goal(local, fitted.get().subtract(entrance.normal().scale(SWEEP_MARGIN)), link);
    }
  }

  public static Vec3 routeLookDirection(Player player, List<PortalLink> route) {
    var eye = PortalEyePose.sample(player);
    Vec3 look = eye.forward();
    for (var link : eye.eyePath().reversed()) look = link.transform().inverse().vector(look);
    for (var link : route) look = link.transform().vector(look);
    return look;
  }

  public static double routeDistance(Player holder, Vec3 target, List<PortalLinkId> references) {
    var eye = PortalEyePose.sample(holder);
    var route = distanceRoute(holder, eye, references);
    return route == null ? Double.POSITIVE_INFINITY : PortalRoutes.distance(eye.position(), target, route);
  }

  public static List<PortalLink> distanceRoute(
      Player holder, PortalEyePose.Pose eye, List<PortalLinkId> references) {
    if (eye.eyePath().isEmpty() && references.isEmpty()) return List.of();
    var eyeRoute = new ArrayList<>(references);
    for (var link : eye.eyePath()) eyeRoute.addFirst(PortalLinkId.fromLink(link.inverse()));
    return resolveRoute(holder, PortalRoutes.simplifyIds(eyeRoute));
  }
}
