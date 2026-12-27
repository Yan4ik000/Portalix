package dev.portalix.client.portal;

import java.util.ArrayDeque;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Match tracker updates to flight steps in the exit's coordinate system. */
final class ProjectileFlight {
  // Keep one normal arrow tracking interval. Relative positions are encoded in units
  // of 1/4096, with up to 1/8000 velocity rounding per axis per tick on older clients.
  private static final int HISTORY_TICKS = 20;
  private static final double POSITION_ERROR = 1.0 / 256;
  private static final double MOTION_ERROR = 1.0 / 2048;

  // Newer arrows and tridents stop .05 blocks off the struck face. This offset
  // is along the face normal, so the embedded pivot can lie off the flight line.
  private static final double HIT_OFFSET = .05;

  record Step(int tick, Vec3 position, Vec3 motion) {
    boolean at(Vec3 point) {
      return position.distanceToSqr(point) <= POSITION_ERROR * POSITION_ERROR;
    }

    boolean reaches(Vec3 target, boolean stopped) {
      if (motion.lengthSqr() == 0) return false;
      double fraction = target.subtract(position).dot(motion) / motion.lengthSqr();
      if (fraction <= 0) return false;
      if (fraction >= 1) return position.add(motion).closerThan(target, POSITION_ERROR);
      double offset = stopped ? HIT_OFFSET : 0;
      return position.add(motion.scale(fraction)).closerThan(target, offset + POSITION_ERROR);
    }

    boolean matchesMotion(Vec3 velocity) {
      return motion.distanceToSqr(velocity) <= MOTION_ERROR * MOTION_ERROR;
    }
  }

  private final ArrayDeque<Step> steps = new ArrayDeque<>();
  private final ArrayDeque<Step> ahead = new ArrayDeque<>();
  private @Nullable Step current;

  @Nullable Step record(int tick, Vec3 position, Vec3 motion) {
    while (!steps.isEmpty() && tick - steps.getFirst().tick >= HISTORY_TICKS) steps.removeFirst();
    // Queued steps have already advanced the tracker codec. Do not match them twice.
    if (!ahead.isEmpty()) {
      current = ahead.removeFirst();
      return current;
    }
    if (current == null || !current.position.equals(position)) {
      current = new Step(tick, position, motion);
      steps.addLast(current);
    } else if (!current.motion.equals(motion)) {
      current = new Step(tick, position, motion);
    }
    return null;
  }

  // The tracker sends velocity before position. A step on the current trajectory
  // carries the velocity after drag and gravity, even when a hit cuts it short.
  @Nullable Vec3 advance(Vec3 position, Vec3 motion, Vec3 target) {
    if (current == null || !current.at(position) || ahead.size() >= HISTORY_TICKS) return null;
    var from = ahead.isEmpty() ? current : ahead.getLast();
    if (from.at(target)) return null;
    // A position-only packet leaves the native step in charge of the new velocity.
    if (current.motion.equals(motion))
      return from.position.add(from.motion).closerThan(target, POSITION_ERROR) ? current.motion : null;
    if (!from.reaches(target, motion.lengthSqr() == 0)) return null;
    ahead.addLast(new Step(from.tick + 1, target, motion));
    return current.motion;
  }

  boolean confirmed(Vec3 position, Vec3 motion) {
    // The vanilla tracker repeats this step in the same bundle. Keep it until the
    // position packet advances the delta codec, even when the crossing already matched.
    for (var step : steps)
      if (step.at(position) && step.matchesMotion(motion)) return true;
    steps.clear();
    current = null;
    ahead.clear();
    return false;
  }

  boolean matchesMotion(Vec3 motion) {
    for (var step : steps)
      if (step.matchesMotion(motion)) return true;
    return false;
  }

  boolean consume(Vec3 position) {
    while (!steps.isEmpty())
      if (steps.removeFirst().at(position)) return true;
    return false;
  }
}
