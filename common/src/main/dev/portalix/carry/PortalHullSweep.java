package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalCollisionWorld;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import dev.portalix.portal.traversal.WorldCollisionShapes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class PortalHullSweep {
  private PortalHullSweep() {}

  static CarryCollisionSweep.Result move(
      Entity entity, AABB hull, Vec3 displacement, CarryAnchor.@Nullable Goal goal) {
    var nodes = new ArrayList<CarryMotionPath.Node>();
    nodes.add(new CarryMotionPath.Node(hull.getCenter(), null));
    var zeroProgress = new HashSet<PortalLink>();
    Vec3 remaining = displacement;
    var normals = new ArrayList<Vec3>();
    while (remaining.lengthSqr() > 1e-20) {
      if (nodes.size() > CarryMotionPath.MAX_POINTS - 4) break;
      var link = PortalEntityCollisions.intersectingPortal(entity, hull, remaining);
      if (link == null) {
        var obstacles = WorldCollisionShapes.boxes(entity, hull.expandTowards(remaining));
        var swept = CarryCollisionSweep.move(hull, remaining, obstacles);
        nodes.addAll(swept.path().nodes().subList(1, swept.path().nodes().size()));
        normals.addAll(swept.contactNormals());
        break;
      }
      var entrance = link.entrance().endpoint();
      var query = hull.expandTowards(remaining);
      var scene = PortalCollisionWorld.query(entity, link, query, hull.getCenter());
      var crossing = scene.crossing(List.of(hull), remaining, entrance)
          .map(PortalCollisionWorld.Passage::crossing);
      // At the rim the aim can miss the opening while the trailing pivot is
      // still inside it. Let the body slide out on the side selected by the ray.
      if (crossing.isPresent() && goal != null && !link.equals(goal.crossing())) {
        scene = scene.blockCrossing(entrance, hull, query);
        crossing = Optional.empty();
      }
      Vec3 wanted = crossing.isPresent() ? remaining.subtract(crossing.get().remaining()) : remaining;
      List<Vec3> path = scene.path(hull, wanted);
      Vec3 moved = path.getLast().subtract(hull.getCenter());
      for (Vec3 point : path.subList(1, path.size()))
        nodes.add(new CarryMotionPath.Node(point, null));
      normals.addAll(
          CarryCollisionSweep.axes(
              (Math.abs(moved.x - wanted.x) > 1e-8 ? 1 : 0)
                  | (Math.abs(moved.y - wanted.y) > 1e-8 ? 2 : 0)
                  | (Math.abs(moved.z - wanted.z) > 1e-8 ? 4 : 0)));
      hull = hull.move(moved);
      if (crossing.isEmpty()
          || Math.abs(PortalAperture.signedDistance(entrance, hull.getCenter()))
              > 1e-7
          || !PortalAperture.containsPassage(entrance, hull.getCenter())) break;
      if (crossing.get().fraction() > 1e-9) zeroProgress.clear();
      else if (!zeroProgress.add(link)) break;
      Vec3 arrival = link.transform().point(hull.getCenter());
      arrival =
          arrival.subtract(
              link.exit()
                  .endpoint()
                  .normal()
                  .scale(PortalAperture.signedDistance(link.exit().endpoint(), arrival)));
      // A floor accepts an off-center pivot even when the upright body must
      // shift sideways to fit the wall exit. Match PortalEntityMovement here.
      var exitHull = PortalPassengerGroup.exitHull(entity, link, hull);
      var fitted = PortalPassengerGroup.fitHull(entity, link.exit().endpoint(), exitHull, arrival);
      if (fitted.isEmpty()) break;
      AABB nextHull = exitHull.move(fitted.get().subtract(exitHull.getCenter()));
      var shift = PortalCollisionWorld.fitArrival(entity, link.inverse(), List.of(nextHull));
      if (shift.isEmpty() || nodes.size() + 2 > CarryMotionPath.MAX_POINTS) break;
      Vec3 exit = fitted.get().add(shift.get());
      nodes.add(new CarryMotionPath.Node(exit, link, exit.subtract(arrival)));
      hull = nextHull.move(shift.get());
      remaining = link.transform().vector(crossing.get().remaining());
      normals.replaceAll(link.transform()::vector);
    }
    return new CarryCollisionSweep.Result(CarryMotionPath.ofNodes(nodes), normals);
  }
}
