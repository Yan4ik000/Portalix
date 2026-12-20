package dev.portalix.portal.physics;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.OptionalDouble;
import net.minecraft.world.phys.Vec3;

public final class PortalBallistics {
  private PortalBallistics() {}

  public static double fallDistance(
      double distance, Vec3 entryUpAtExit, Vec3 exitVelocity, double gravity) {
    double alignment = Math.clamp(entryUpAtExit.y, 0, 1);
    double carried = distance * alignment;
    if (alignment == 1 || exitVelocity.y >= 0 || gravity <= 0) return carried;

    // Vanilla counts blocks fallen. Only the new downward energy needs an equivalent
    // drop height, since the incoming fall is already accounted for in distance.
    double retainedSpeed = Math.max(0, -exitVelocity.dot(entryUpAtExit)) * alignment;
    double added = exitVelocity.y * exitVelocity.y - retainedSpeed * retainedSpeed;
    return carried + Math.max(0, added) / (2 * gravity);
  }

  public static Vec3 velocity(Vec3 tickVelocity, double gravity, double time) {
    return tickVelocity.add(0, gravity * (.5 - time), 0);
  }

  public static Vec3 displacement(Vec3 tickVelocity, double gravity, double time, double duration) {
    return velocity(tickVelocity, gravity, time)
        .scale(duration)
        .add(0, -gravity * duration * duration / 2, 0);
  }

  public static OptionalDouble crossing(
      PortalEndpoint portal, Vec3 center, Vec3 tickVelocity, double gravity, double time) {
    double distance = PortalAperture.signedDistance(portal, center);
    if (distance < -1e-5) return OptionalDouble.empty();
    distance = Math.max(0, distance);
    Vec3 velocity = velocity(tickVelocity, gravity, time);
    double speed = velocity.dot(portal.normal());
    double acceleration = -gravity * portal.normal().y;
    double duration;
    if (Math.abs(acceleration) < 1e-12) {
      if (speed >= 0) return OptionalDouble.empty();
      duration = -distance / speed;
    } else {
      double discriminant = speed * speed - 2 * acceleration * distance;
      if (discriminant < 0) return OptionalDouble.empty();
      double inwardSpeed = -Math.sqrt(discriminant);
      duration = (inwardSpeed - speed) / acceleration;
    }
    if (duration < 0 || duration > 1 - time) return OptionalDouble.empty();
    return OptionalDouble.of(duration);
  }
}
