package dev.portalix.client.portal;

import com.google.common.collect.MapMaker;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.MinecraftEntityMotion;
import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Render time for entities whose native tracker applies network positions immediately. */
public final class PortalEntityPlayback {
  private record Arrival(double time, int tick, Vec3 start, Vec3 end, List<Crossing> route,
                         @Nullable Approach approach, int replayTicks) {
    boolean active(double now) {
      if (replayTicks > 0) return now < tick + replayTicks + 1;
      return now < (approach == null ? time + 1 : tick + 3);
    }
  }

  private record Approach(Vec3 point, double ticks) {
    static Approach to(Vec3 start, Crossing crossing) {
      Vec3 point = crossing.previousFeet();
      Vec3 offset = point.subtract(start);
      double speed = crossing.velocity().length();
      if (speed == 0 || offset.dot(crossing.beforeFeet().subtract(point)) <= 0)
        return new Approach(start, 0);
      return new Approach(point, offset.length() / speed);
    }
  }

  public record Pose(Vec3 feet, List<PortalLink> rewind) {}
  private static final Map<Entity, Arrival> arrivals = new MapMaker().weakKeys().makeMap();

  private PortalEntityPlayback() {}

  public static void receive(Entity entity, List<Crossing> route, Vec3 end) {
    float partial = entity.level().tickRateManager().isEntityFrozen(entity)
        ? MinecraftEntityMotion.partial(Minecraft.getInstance())
        : PortalixClient.partialTick();
    double time = entity.tickCount + (double) partial;
    var previous = arrivals.get(entity);
    var remaining = new ArrayList<Crossing>();
    Vec3 start;
    if (previous != null && previous.active(time)) {
      var sample = sample(entity, partial, previous);
      start = sample.position();
      remaining.addAll(previous.route.subList(sample.crossings().size(), previous.route.size()));
    } else {
      start = PortalEyePose.renderedFeet(entity, partial);
    }
    var approach = entity instanceof Projectile && remaining.isEmpty() && !route.isEmpty()
        ? Approach.to(start, route.getFirst()) : null;
    remaining.addAll(route);
    // A matching prediction has already crossed. The tracker restores the exit position
    // and repeats the steps since that crossing, including the one currently on screen.
    int replayTicks = entity instanceof Projectile && remaining.isEmpty()
        ? EntityPortalState.of(entity).cameraHistory().ticksSinceCrossing(entity.tickCount) : 0;
    if (replayTicks > 0) end = entity.position();
    arrivals.put(entity, new Arrival(time, entity.tickCount, start, end, List.copyOf(remaining), approach, replayTicks));
  }

  private static PortalInterpolationPath.Sample sample(Entity entity, float partial, Arrival arrival) {
    double elapsed = Math.max(0, entity.tickCount + (double) partial - arrival.time);
    if (arrival.approach != null) return projectile(entity, arrival, elapsed);
    if (arrival.replayTicks > 0) {
      int replayed = arrival.tick + arrival.replayTicks;
      Vec3 target = entity.tickCount < replayed ? arrival.end : entity.position();
      return new PortalInterpolationPath.Sample(
          arrival.start.lerp(target, elapsed / (replayed + 1 - arrival.time)), List.of());
    }
    Vec3 end = entity.tickCount == arrival.tick ? arrival.end
        : new Vec3(entity.xOld, entity.yOld, entity.zOld).lerp(entity.position(), partial);
    return PortalInterpolationPath.render(
        arrival.route, arrival.start, end, Math.clamp(elapsed, 0, 1), PortalBodyPose.pivotHeight(entity));
  }

  private static PortalInterpolationPath.Sample projectile(Entity entity, Arrival arrival, double elapsed) {
    // The packet, xOld and the current position preserve two steps after the crossing.
    // Rejoin the native clock by the end of those steps, without cutting across gravity
    // bends or extrapolating past an impact.
    var approach = arrival.approach;
    double phase = arrival.time - arrival.tick;
    double t = elapsed / (3 - phase);
    double progress = elapsed - approach.ticks + (phase + approach.ticks) * t * t * (3 - 2 * t);
    if (progress < 0)
      return new PortalInterpolationPath.Sample(
          arrival.start.lerp(approach.point, 1 + progress / approach.ticks), List.of());
    var crossing = PortalInterpolationPath.render(
        arrival.route, approach.point, arrival.end, Math.min(1, progress), 0);
    if (progress <= 1) return crossing;
    Vec3 point;
    if (entity.tickCount == arrival.tick + 1) point = arrival.end.lerp(entity.position(), progress - 1);
    else {
      var previous = new Vec3(entity.xOld, entity.yOld, entity.zOld);
      point = progress < 2 ? arrival.end.lerp(previous, progress - 1)
          : previous.lerp(entity.position(), progress - 2);
    }
    return new PortalInterpolationPath.Sample(point, crossing.crossings());
  }

  public static @Nullable Pose pose(Entity entity, float partial) {
    var arrival = arrivals.get(entity);
    if (arrival != null && arrival.active(entity.tickCount + (double) partial)) {
      var sample = sample(entity, partial, arrival);
      var remaining = arrival.route.subList(sample.crossings().size(), arrival.route.size());
      if (remaining.isEmpty()) return new Pose(sample.position(), List.of());
      double height = PortalBodyPose.pivotHeight(entity);
      Vec3 pivot = sample.position().add(0, height, 0);
      for (var crossing : remaining) pivot = crossing.link().transform().point(pivot);
      return new Pose(pivot.subtract(0, height, 0),
          remaining.reversed().stream().map(c -> c.link().inverse()).toList());
    }
    if (arrival != null) arrivals.remove(entity);
    var history = EntityPortalState.of(entity).cameraHistory();
    if (!history.hasRenderPosition(entity.tickCount)) return null;
    return new Pose(PortalEyePose.renderedFeet(entity, partial), history.rewind(entity.tickCount - 1 + (double) partial));
  }

  public static void clear() {
    arrivals.clear();
    PortalBodyPose.clear();
  }

  public static void reset(Entity entity) {
    arrivals.remove(entity);
    PortalBodyPose.reset(entity);
  }
}
