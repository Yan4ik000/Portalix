package dev.portalix.client.carry.prediction;

import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryFollowMotion;
import dev.portalix.carry.EntityCarryWorld;
import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalTopology;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

final class CarryInterpolation {
  private Vec3 position;
  private double sampledAt;
  private final List<PortalLink> inputFrame = new ArrayList<>();
  private final EntityCarryWorld collisions;

  CarryInterpolation(Entity entity, Vec3 position, double now) {
    collisions = new EntityCarryWorld(entity, inputFrame);
    sampledAt = now;
    this.position = position;
  }

  Vec3 position() {
    return position;
  }

  AABB bounds() {
    var hull = collisions.bounds();
    return hull.move(position.subtract(hull.getCenter()));
  }

  double sampledAt() {
    return sampledAt;
  }

  void stop(double now) {
    sampledAt = now;
  }

  Vec3 inputPosition() {
    Vec3 point = position;
    for (var link : inputFrame.reversed()) point = link.transform().inversePoint(point);
    return point;
  }

  private List<PortalLink> visibleRoute(List<PortalLink> route) {
    if (inputFrame.isEmpty()) return route;
    var path = new ArrayList<>(route);
    for (var link : inputFrame) PortalRoutes.append(path, link);
    return path;
  }

  Quaternionf rotation() {
    if (!inputFrame.isEmpty() && PortalBodyPose.pivotHeight(collisions.entity()) != 0)
      return PortalBodyPose.uprightRotation(collisions.entity(), inputFrame);
    var rotation = new Quaternionf();
    for (var link : inputFrame) rotation.premul(link.transform().rotation());
    return rotation;
  }

  void rebase(PortalLink link) {
    if (!inputFrame.isEmpty() && PortalRoutes.sameIdentity(inputFrame.getFirst(), link)) inputFrame.removeFirst();
    else inputFrame.addFirst(link.inverse());
  }

  private void cross(PortalLink link) {
    PortalRoutes.append(inputFrame, link);
    PortalBodyPose.crossed(collisions.entity(), link);
  }

  boolean hasRetiredFrame() {
    if (inputFrame.isEmpty()) return false;
    var links = PortalTopology.links(collisions.entity().level());
    for (var link : inputFrame) if (PortalRoutes.resolve(link, links) == null) return true;
    return false;
  }

  Vec3 sample(Vec3 desired, double time) {
    if (time <= sampledAt) return position;
    for (var link : inputFrame) desired = link.transform().point(desired);
    var path = collisions.sweep(position, desired, null).path();
    position = path.end();
    for (var link : path.crossings(1)) cross(link);
    sampledAt = time;
    return position;
  }

  void follow(CarryFollowMotion motion,
      CarryAnchor.HoldTarget target, List<PortalLink> route, double now) {
    double elapsed = now - sampledAt;
    if (elapsed <= 0) return;
    // The local path can cross a portal before the entity's network position does.
    var path = visibleRoute(route);
    var goal = target.goal(collisions.entity(), path, bounds());
    var step = motion.step(collisions, position, goal, elapsed * GunFireTiming.TICK_SECONDS);
    position = step.end();
    for (var link : step.crossings(1)) cross(link);
    sampledAt = now;
  }
}
