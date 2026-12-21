package dev.portalix.portal.physics;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.geometry.PortalTransform;
import java.util.OptionalDouble;
import net.minecraft.world.phys.Vec3;

/**
 * Computes minimum launch speeds when exiting upward-facing or tilted portals so players
 * and objects clear the opening lip cleanly.
 *
 * <p>Reference speeds are expressed in scaled units (40 distance units per block, 20 ticks
 * per second), converted to blocks/tick by {@link #SPEED_UNIT}.
 */
public final class PortalExitVelocity {
  /** Threshold cosine (~30 degrees from vertical) classifying a portal as floor-facing. */
  public static final double FLOOR_NORMAL = 0.8660253882408142;
  /** Conversion from scaled units/second to blocks/tick: {@code 1 / (20 ticks/s * 40 units/block)}. */
  private static final double SPEED_UNIT = 0.00125;
  private static final double PLAYER_FLOOR_SPEED = 300 * SPEED_UNIT;
  /** Target upward clearance above a floor exit (75 units / 40 units per block). */
  private static final double PLAYER_FLOOR_RISE = 1.875;

  private PortalExitVelocity() {}

  /** Returns whether the portal normal lies within 30 degrees of straight up. */
  public static boolean isFloor(PortalEndpoint endpoint) {
    return endpoint.normal().y > FLOOR_NORMAL;
  }

  public static OptionalDouble minimumExitSpeed(
      boolean player,
      PortalEndpoint entrance,
      PortalEndpoint exit,
      Vec3 exitHullCenter,
      double hullHeight,
      double gravity,
      double airDrag) {
    if (isFloor(exit)) {
      return OptionalDouble.of(
          player
              ? playerFloorExitSpeed(gravity, airDrag)
              : (isFloor(entrance) ? 225 : 50) * SPEED_UNIT);
    }
    double normalY = exit.normal().y;
    // Below 30 degrees above horizontal (sin 30° = 0.5), exiting requires no extra lip boost.
    if (!player || normalY <= .5 || gravity == 0) return OptionalDouble.empty();
    // Solve the ballistic trajectory along the exit normal so the player's feet clear
    // the lower lip of the tilted opening, capped at the standard floor launch speed.
    Vec3 foot = exitHullCenter.add(0, -hullHeight / 2, 0);
    Vec3 toLip = exit.center().subtract(exit.up().scale(exit.height() / 2)).subtract(foot);
    toLip = toLip.subtract(exit.right().scale(toLip.dot(exit.right())));
    double distance = Math.sqrt(toLip.x * toLip.x + toLip.z * toLip.z);
    double horizontalNormal =
        Math.sqrt(exit.normal().x * exit.normal().x + exit.normal().z * exit.normal().z);
    double a = -2 * normalY * (horizontalNormal * distance - normalY * toLip.y);
    double c = distance * distance * gravity;
    if (a >= 0 || c <= 0) return OptionalDouble.empty();
    return OptionalDouble.of(Math.min(Math.sqrt(-c / a), PLAYER_FLOOR_SPEED));
  }

  public static Vec3 forPlayer(Vec3 velocity, Vec3 exitNormal, double minimumSpeed) {
    double outward = velocity.dot(exitNormal);
    return outward < minimumSpeed
        ? velocity.add(exitNormal.scale(minimumSpeed - outward))
        : velocity;
  }

  public static Vec3 forEntity(Vec3 velocity, Vec3 exitNormal, double minimumSpeed) {
    double speed = velocity.length();
    if (speed >= minimumSpeed) return velocity;
    return speed == 0 ? exitNormal.scale(minimumSpeed) : velocity.scale(minimumSpeed / speed);
  }

  public static Vec3 adjustedVelocity(
      PortalTransform transform,
      Vec3 incomingVelocity,
      Vec3 exitHullCenter,
      double hullHeight,
      double gravity) {
    Vec3 velocity = transform.vector(incomingVelocity);
    OptionalDouble minimum =
        minimumExitSpeed(
            false, transform.entrance(), transform.exit(), exitHullCenter, hullHeight, gravity, 1);
    if (minimum.isPresent())
      velocity = forEntity(velocity, transform.exit().normal(), minimum.getAsDouble());
    return velocity;
  }

  public static Vec3 toPlayerVelocity(
      PortalTransform transform,
      Vec3 incomingVelocity,
      Vec3 exitHullCenter,
      double hullHeight,
      double gravity,
      double airDrag) {
    OptionalDouble minimum =
        minimumExitSpeed(
            true,
            transform.entrance(),
            transform.exit(),
            exitHullCenter,
            hullHeight,
            gravity,
            airDrag);
    Vec3 velocity = transform.vector(incomingVelocity);
    return minimum.isPresent()
        ? forPlayer(velocity, transform.exit().normal(), minimum.getAsDouble())
        : velocity;
  }

  public static double playerFloorExitSpeed(double gravity, double airDrag) {
    if (gravity <= 0 || airDrag == 0) return PLAYER_FLOOR_SPEED;
    // Preserve the minimum launch rise using vanilla v[n+1] = (v[n] - g) * drag.
    double ticks = Math.ceil(Math.sqrt(2 * PLAYER_FLOOR_RISE / gravity));
    double sum;
    double gravityLoss;
    if (airDrag == 1) {
      sum = ticks;
      gravityLoss = gravity * ticks * (ticks + 1) / 2;
    } else {
      sum = airDrag * -Math.expm1(ticks * Math.log(airDrag)) / (1 - airDrag);
      gravityLoss = gravity * airDrag / (1 - airDrag) * (ticks - sum);
    }
    return Math.max(PLAYER_FLOOR_SPEED, (PLAYER_FLOOR_RISE + gravityLoss) / sum);
  }
}
