package dev.portalix.client.carry.prediction;

import dev.portalix.carry.BlockLanding;
import dev.portalix.portal.geometry.PortalTransform;
import java.util.ArrayList;
import net.minecraft.world.phys.Vec3;

/** Plays server positions on a continuous clock, independent of packet delivery batches. */
final class CarryPlayback {
  private record Snapshot(long tick, Vec3 position, Vec3 velocity) {
    Snapshot transform(PortalTransform transform) {
      return new Snapshot(tick, transform.point(position), transform.vector(velocity));
    }
  }

  private record Slide(Vec3 from, Vec3 destination, double start) {
    Vec3 sample(double now) {
      return from.lerp(destination, BlockLanding.slideProgress(now - start));
    }
  }

  private static final int BUFFER_TICKS = 2;
  private static final int MAX_SNAPSHOTS = 8;
  private final ArrayList<Snapshot> snapshots = new ArrayList<>(MAX_SNAPSHOTS);
  private Vec3 previousPosition;
  private final boolean flight;
  private double cursor;
  private double sampledAt;
  private double rate = 1;
  private CarryPositionCorrection correction;
  private Slide slide;

  CarryPlayback(long tick, Vec3 position, Vec3 velocity, boolean flight, double now, Vec3 displayed) {
    this.flight = flight;
    // Observer movement needs the next endpoint even if two ticks arrive together.
    // In flight the packet already contains the velocity for the next physics step.
    cursor = flight ? tick : tick - BUFFER_TICKS;
    sampledAt = now;
    snapshots.add(new Snapshot(tick, position, velocity));
    correction = new CarryPositionCorrection(displayed.subtract(position), now);
  }

  void slideTo(Vec3 destination, double now, Vec3 displayed) {
    // Slide packets describe the last step, not a velocity to extrapolate.
    // Follow the same easing as the server from the pose visible at touchdown.
    if (slide == null || !slide.destination.equals(destination))
      slide = new Slide(displayed, destination, now);
  }

  void receive(long tick, Vec3 position, Vec3 velocity, double now) {
    if (tick <= snapshots.getLast().tick) return;
    Vec3 previous = sample(now);
    if (slide != null) {
      // The support disappeared or the destination became occupied.
      slide = null;
      snapshots.clear();
      previousPosition = null;
      cursor = tick;
    }
    snapshots.add(new Snapshot(tick, position, velocity));
    double target = flight ? tick : tick - BUFFER_TICKS;
    double error = target - cursor;
    // Change playback speed, never jump back to an older server tick on delivery.
    rate = 1 + Math.clamp(error * .1, -.25, .25);
    if (snapshots.size() > MAX_SNAPSHOTS) {
      // A stalled connection can deliver more history than is still useful.
      cursor = target;
      discardPlayed();
    }
    Vec3 change = previous.subtract(position());
    if (change.distanceToSqr(correction.offset(sampledAt)) > 1e-12)
      correction = new CarryPositionCorrection(change, sampledAt);
  }

  Vec3 sample(double now) {
    if (slide != null) {
      sampledAt = Math.max(sampledAt, now);
      return slide.sample(sampledAt);
    }
    if (now > sampledAt) {
      cursor = Math.min(snapshots.getLast().tick + (flight ? 2 : 0), cursor + (now - sampledAt) * rate);
      sampledAt = now;
      discardPlayed();
    }
    return position().add(correction.offset(sampledAt));
  }

  private void discardPlayed() {
    while (snapshots.size() > 1 && snapshots.get(1).tick <= cursor)
      previousPosition = snapshots.removeFirst().position;
  }

  private Vec3 position() {
    var first = snapshots.getFirst();
    double elapsed = cursor - first.tick;
    if (elapsed <= 0 && previousPosition == null) return first.position;
    if (!flight) {
      // The holder's movement packets can also reach the server in pairs. Interpolate
      // between segment midpoints so a repeated position followed by a double step
      // still produces two equal displacements on the observer.
      Vec3 from = previousPosition == null ? first.position : previousPosition.lerp(first.position, .5);
      if (snapshots.size() == 1) return from;
      var next = snapshots.get(1);
      return from.lerp(first.position.lerp(next.position, .5), elapsed / (next.tick - first.tick));
    }
    if (snapshots.size() > 1) {
      var next = snapshots.get(1);
      return first.position.lerp(next.position, elapsed / (next.tick - first.tick));
    }
    double braking = Math.clamp(elapsed - 1, 0, 1);
    return first.position.add(first.velocity.scale(Math.min(elapsed, 1) + braking * (1 - .5 * braking)));
  }

  void transform(PortalTransform transform) {
    if (slide != null)
      slide = new Slide(transform.point(slide.from), transform.point(slide.destination), slide.start);
    snapshots.replaceAll(snapshot -> snapshot.transform(transform));
    if (previousPosition != null) previousPosition = transform.point(previousPosition);
    correction = correction.transform(transform);
  }
}
