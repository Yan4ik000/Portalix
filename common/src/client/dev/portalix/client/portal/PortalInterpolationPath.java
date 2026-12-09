package dev.portalix.client.portal;

import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.traversal.PortalEntityAngles;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class PortalInterpolationPath {
  private final List<Crossing> crossings = new ArrayList<>();

  public void append(List<Crossing> route) {
    crossings.addAll(route);
  }

  public boolean isEmpty() {
    return crossings.isEmpty();
  }

  public Crossing first() {
    return crossings.getFirst();
  }

  public List<Crossing> crossings() {
    return List.copyOf(crossings);
  }

  public void removeFirst() {
    crossings.removeFirst();
  }

  public void clear() {
    crossings.clear();
  }

  public PortalLookAngles sourceAngles(Entity entity, float yaw, float pitch) {
    return sourceAngles(entity, crossings, yaw, pitch);
  }

  static PortalLookAngles sourceAngles(Entity entity, List<Crossing> crossings, float yaw, float pitch) {
    var angles = new PortalLookAngles(yaw, pitch);
    for (var crossing : crossings.reversed())
      angles =
          PortalEntityAngles.transform(
              entity, crossing.link().transform().inverse(), angles.yaw(), angles.pitch());
    return angles;
  }

  public Vec3 sourceVector(Vec3 vector) {
    return sourceVector(crossings, vector);
  }

  static Vec3 sourceVector(List<Crossing> crossings, Vec3 vector) {
    for (var crossing : crossings.reversed())
      vector = crossing.link().transform().inverse().vector(vector);
    return vector;
  }

  public Sample advance(Vec3 position, Vec3 target, double alpha) {
    var sample = sample(crossings, position, target, alpha, false);
    crossings.subList(0, sample.crossings().size()).clear();
    return sample;
  }

  static Sample render(List<Crossing> route, Vec3 position, Vec3 target, double alpha) {
    return sample(route, position, target, alpha, true);
  }

  private static Sample sample(List<Crossing> crossings, Vec3 position, Vec3 target, double alpha,
      boolean render) {
    double length = 0;
    Vec3 cursor = position;
    for (var crossing : crossings) {
      length += cursor.distanceTo(crossing.beforeFeet());
      cursor = crossing.afterFeet();
    }
    length += cursor.distanceTo(target);
    double distance = length * alpha;
    double remaining = distance;
    var passed = new ArrayList<TimedCrossing>();
    for (var crossing : crossings) {
      double approach = position.distanceTo(crossing.beforeFeet());
      if (remaining < approach && alpha < 1) break;
      remaining = Math.max(0, remaining - approach);
      passed.add(
          new TimedCrossing(crossing, distance == 0 ? 0 : (distance - remaining) / distance));
      position = crossing.afterFeet();
    }
    var next = passed.size() == crossings.size() ? null : crossings.get(passed.size());
    Vec3 end = next == null ? target : next.beforeFeet();
    double segment = position.distanceTo(end);
    // Fitting an upright hitbox at the exit can move its feet relative to the transformed model.
    if (render && next != null) end = next.link().transform().inverse().point(next.afterFeet());
    return new Sample(
        segment == 0 ? end : position.lerp(end, Math.min(1, remaining / segment)),
        List.copyOf(passed));
  }

  public record TimedCrossing(Crossing crossing, double fraction) {}

  public record Sample(Vec3 position, List<TimedCrossing> crossings) {}
}
