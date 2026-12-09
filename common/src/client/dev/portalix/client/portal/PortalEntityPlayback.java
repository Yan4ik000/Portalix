package dev.portalix.client.portal;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Render time for entities whose native tracker applies network positions immediately. */
public final class PortalEntityPlayback {
  private record Arrival(double time, int tick, Vec3 start, Vec3 end, List<Crossing> route) {}
  public record Pose(Vec3 feet, List<PortalLink> rewind) {}
  private static final WeakHashMap<Entity, Arrival> arrivals = new WeakHashMap<>();

  private PortalEntityPlayback() {}

  public static void receive(Entity entity, List<Crossing> route, Vec3 end) {
    var delta = Minecraft.getInstance().getDeltaTracker();
    float partial = delta.getGameTimeDeltaPartialTick(!entity.level().tickRateManager().isEntityFrozen(entity));
    double time = entity.tickCount + (double) partial;
    var previous = arrivals.get(entity);
    var remaining = new ArrayList<Crossing>();
    Vec3 start;
    if (previous != null && time - previous.time < 1) {
      var sample = sample(entity, partial, previous);
      start = sample.position();
      remaining.addAll(previous.route.subList(sample.crossings().size(), previous.route.size()));
    } else {
      start = PortalEyePose.renderedFeet(entity, partial);
    }
    remaining.addAll(route);
    arrivals.put(entity, new Arrival(time, entity.tickCount, start, end, List.copyOf(remaining)));
  }

  private static PortalInterpolationPath.Sample sample(Entity entity, float partial, Arrival arrival) {
    Vec3 end = entity.tickCount == arrival.tick ? arrival.end : entity.oldPosition().lerp(entity.position(), partial);
    double elapsed = entity.tickCount + (double) partial - arrival.time;
    return PortalInterpolationPath.render(arrival.route, arrival.start, end, Math.clamp(elapsed, 0, 1));
  }

  public static @Nullable Pose pose(Entity entity, float partial) {
    var arrival = arrivals.get(entity);
    if (arrival != null && entity.tickCount + (double) partial - arrival.time < 1) {
      var sample = sample(entity, partial, arrival);
      Vec3 feet = sample.position();
      var remaining = arrival.route.subList(sample.crossings().size(), arrival.route.size());
      for (var crossing : remaining) feet = crossing.link().transform().point(feet);
      return new Pose(feet, remaining.reversed().stream().map(c -> c.link().inverse()).toList());
    }
    if (arrival != null) arrivals.remove(entity);
    var history = EntityPortalState.of(entity).cameraHistory();
    if (!history.hasRenderPosition(entity.tickCount)) return null;
    return new Pose(PortalEyePose.renderedFeet(entity, partial), history.rewind(entity.tickCount - 1 + (double) partial));
  }

  public static void clear() {
    arrivals.clear();
  }

  public static void reset(Entity entity) {
    arrivals.remove(entity);
  }
}
