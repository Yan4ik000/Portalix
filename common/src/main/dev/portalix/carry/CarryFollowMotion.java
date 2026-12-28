package dev.portalix.carry;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CarryFollowMotion {
  private static final double RESPONSE = 18.0;
  private Vec3 velocity;
  private @Nullable Vec3 trackingError;
  private final CarryPathfinder path = new CarryPathfinder();

  public CarryFollowMotion(Vec3 initialVelocity) {
    this.velocity = initialVelocity;
  }

  public void reset(Vec3 actualVelocity) {
    velocity = actualVelocity;
    trackingError = null;
    path.clear();
  }

  public CarryMotionPath step(
      CarryCollisionWorld collisions, Vec3 current, CarryAnchor.Goal desired, double seconds) {
    if (seconds <= 0.0) return CarryMotionPath.stationary(current);
    Vec3 fit = desired.crossing() == null ? collisions.fitOpening(current, desired.point()) : null;
    if (fit != null) path.clear();
    Vec3 target = fit != null ? fit : path.steeringTarget(collisions, current, desired);
    // Only a freely moving aim carries its displacement directly into the next
    // frame. Fitting the hull to a jamb or wall can change the goal in one step.
    boolean tracking = fit == null && !path.hasDetour() && desired.crossing() == null && target.equals(desired.aim());
    if (!tracking) trackingError = null;
    if (path.hasDetour()) return followDetour(collisions, current, desired, seconds);
    Vec3 error = trackingError == null ? current.subtract(target) : trackingError;
    double decay = Math.exp(-RESPONSE * seconds);
    Vec3 offset = tracking ? error.scale(decay) : new Vec3(
        approach(error.x, decay), approach(error.y, decay), approach(error.z, decay));
    var swept = collisions.sweep(current, target.add(offset), desired);
    velocity = swept.path().movement().scale(1.0 / seconds);
    trackingError = tracking && swept.contactNormals().isEmpty()
        ? swept.path().end().subtract(swept.path().point(target)) : null;
    return swept.path();
  }

  private static double approach(double error, double decay) {
    // A wall can block forward travel until the other axes fit exactly. Approach
    // each limit independently, reaching it in finite time without overshooting.
    double margin = CarryAnchor.SWEEP_MARGIN;
    return Math.copySign(Math.max(0, (Math.abs(error) + margin) * decay - margin), error);
  }

  private CarryMotionPath followDetour(
      CarryCollisionWorld collisions, Vec3 current, CarryAnchor.Goal desired, double seconds) {
    List<Vec3> route = path.remainingWaypoints();
    double distance = 0.0;
    Vec3 previous = current;
    for (Vec3 point : route) {
      distance += previous.distanceTo(point);
      previous = point;
    }
    if (distance <= 1.0E-12) {
      velocity = Vec3.ZERO;
      return CarryMotionPath.stationary(current);
    }

    double speed = velocity.length();
    double tangent = RESPONSE * distance - speed;
    double decay = Math.exp(-RESPONSE * seconds);
    double remaining = (distance + tangent * seconds) * decay;
    double travel = Math.clamp(distance - remaining, 0.0, distance);
    double nextSpeed = Math.max(0.0, (speed + RESPONSE * tangent * seconds) * decay);
    if (travel >= distance) nextSpeed = 0.0;
    List<CarryMotionPath.Node> traversed = new ArrayList<>();
    traversed.add(new CarryMotionPath.Node(current, null));
    for (Vec3 point : route) {
      if (traversed.size() > CarryMotionPath.MAX_POINTS - 4) break;
      Vec3 delta = point.subtract(current);
      double span = delta.length();
      if (span <= 1.0E-12) {
        path.popWaypoint(point);
        continue;
      }
      double amount = Math.min(travel, span);
      Vec3 requested = current.add(delta.scale(amount / span));
      var swept = collisions.sweep(current, requested, desired);
      Vec3 resolved = swept.path().end();
      velocity = swept.constrain(delta.scale(nextSpeed / span));
      traversed.addAll(swept.path().nodes().subList(1, swept.path().nodes().size()));
      if (swept.path().nodes().stream().anyMatch(n -> n.crossing() != null)) {
        break;
      }
      if (requested.distanceToSqr(resolved) > 1.0E-14) break;
      current = resolved;
      if (amount >= span) path.popWaypoint(point);
      travel -= amount;
      if (travel <= 1.0E-12) break;
    }
    return CarryMotionPath.ofNodes(traversed);
  }
}
