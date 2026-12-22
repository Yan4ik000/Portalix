package dev.portalix.client.carry.prediction;

import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryCollisionWorld;
import dev.portalix.carry.CarryFollowMotion;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

final class CarryInterpolation {
  private Vec3 position;
  private double sampledAt;
  private final List<PortalLink> inputFrame = new ArrayList<>();

  CarryInterpolation(Vec3 position, double now) {
    sampledAt = now;
    this.position = position;
  }

  Vec3 position() {
    return position;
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

  Quaternionf rotation() {
    var rotation = new Quaternionf();
    for (var link : inputFrame) rotation.premul(link.transform().rotation());
    return rotation;
  }

  void rebase(PortalLink link) {
    if (!inputFrame.isEmpty() && PortalRoutes.sameIdentity(inputFrame.getFirst(), link)) inputFrame.removeFirst();
    else inputFrame.addFirst(link.inverse());
  }

  Vec3 sample(CarryCollisionWorld collisions, Vec3 desired, double time) {
    if (time <= sampledAt) return position;
    for (var link : inputFrame) desired = link.transform().point(desired);
    var path = collisions.sweep(position, desired).path();
    position = path.end();
    for (var link : path.crossings(1)) PortalRoutes.append(inputFrame, link);
    sampledAt = time;
    return position;
  }

  void follow(CarryCollisionWorld collisions, CarryFollowMotion motion,
      CarryAnchor.HoldTarget target, List<PortalLink> route, double now) {
    double elapsed = now - sampledAt;
    if (elapsed <= 0) return;
    // The local path can cross a portal before the entity's network position does.
    var path = new ArrayList<>(route);
    for (var link : inputFrame) PortalRoutes.append(path, link);
    var hull = collisions.bounds();
    var goal = target.goal(path, hull.move(position.subtract(hull.getCenter())));
    var step = motion.step(collisions, position, goal, elapsed * GunFireTiming.TICK_SECONDS);
    position = step.end();
    for (var link : step.crossings(1)) PortalRoutes.append(inputFrame, link);
    sampledAt = now;
  }
}
