package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Native projectiles tick under normal drag, gravity and portal collision handling. */
final class ProjectileScene {
  private static final double LANE_OFFSET = 3;
  private record Flight(String id, double lift) {}
  private static final List<Flight> FLIGHTS = List.of(
      new Flight("snowball", .12), new Flight("arrow", .18),
      // The bottle must clear the lintel with gravity applied after movement
      // and stay above the floor past the exit with gravity applied before it.
      new Flight("experience_bottle", .325), new Flight("egg", .12),
      new Flight("ender_pearl", .12), new Flight("splash_potion", .20),
      new Flight("trident", .18), new Flight("wind_charge", 0));

  private final Arena arena;
  private final Course c;

  ProjectileScene(Arena arena) {
    this.arena = arena;
    c = arena.c;
  }

  void run() {
    arena.pillars();
    c.teleport(36.5, 80, .5, 90, 4);
    arena.pair();
    c.await("Continuous floor beyond the exit", 60, () -> c.readClient(mc -> {
      for (int z = -4; z <= 9; z++)
        if (!mc.level.getBlockState(new BlockPos(30, 79, z)).is(Blocks.STONE)) return false;
      return true;
    }));
    c.ticks(10);
    fireworkImpact();
    var failures = new ArrayList<AssertionError>();
    var flights = new ArrayList<>(FLIGHTS);
    if (BuiltInRegistries.ENTITY_TYPE.keySet().stream().anyMatch(id -> id.toString().equals("minecraft:ice_ball")))
      flights.add(new Flight("ice_ball", .12));
    for (var flight : flights) {
      c.label("Portal flight / " + flight.id.replace('_', ' '));
      c.startTiming(flight.id);
      try {
        if (flight.id.equals("arrow")) {
          arrow(flight, "arrow", 81);
          arrow(flight, "arrowHigh", 81.84);
          arrow(flight, "arrowLow", 80.18);
        } else {
          observe(flight, flight.id, 81.13, null);
          if (flight.id.equals("trident")) {
            c.label("Trident / queued updates at exit");
            observe(flight, "tridentBurst", 81.13, null);
          }
        }
      } catch (AssertionError failure) {
        failures.add(new AssertionError(flight.id + ": " + failure.getMessage(), failure));
      } finally {
        c.stopTiming();
      }
    }
    if (!failures.isEmpty()) {
      var error = new AssertionError("Failed projectile checks: " + failures.size());
      failures.forEach(error::addSuppressed);
      throw error;
    }
  }

  private void fireworkImpact() {
    c.label("Firework hits a mob just beyond the exit");
    int target = arena.spawn("cow", Arena.BACK.add(0, -1, 1), mob -> {});
    try {
      var rocket = c.readServer(p -> {
        var entity = new FireworkRocketEntity(p.level(), new ItemStack(Items.FIREWORK_ROCKET),
            Arena.IN, Arena.FRONT.y, Arena.FRONT.z - 3.25, true);
        entity.setDeltaMovement(0, 0, 1);
        c.check(p.level().addFreshEntity(entity), "Firework launches");
        return entity;
      });
      try {
        c.await("Rocket hits the target", 9, () -> c.readServer(p -> rocket.isRemoved()));
        c.check(c.readServer(p -> rocket.position().distanceTo(Arena.BACK) < 1.5),
            "The firework explodes at the exit, beside the target");
      } finally {
        c.server(p -> rocket.discard());
      }
    } finally {
      arena.discard(target);
    }
  }

  private int launch(Flight flight, double x, double height) {
    return arena.spawn(flight.id, new Vec3(x, height, .75),
        entity -> entity.setDeltaMovement(new Vec3(0, flight.lift, .56)));
  }

  private void arrow(Flight flight, String name, double height) {
    // The parallel lane has the same stone floor, with no blocks or portals in the flight path.
    c.label("Arrow / open lane at Y " + height);
    int id = launch(flight, Arena.IN - LANE_OFFSET, height);
    var path = new ArrayList<Vec3>();
    path.add(new Vec3(Arena.IN, height, .75));
    boolean landed = false;
    try {
      Sample previous = null;
      for (int tick = 0; tick < 30; tick++) {
        var sample = c.readServer(p -> {
          var arrow = p.level().getEntity(id);
          var current = locate(arrow);
          // A client tick can straddle two server ticks. Keep both ends of the native
          // movement segment so a chord across the arc cannot look like a vertical error.
          if (current.tick > 0 && arrow.zo > path.getLast().z)
            path.add(new Vec3(arrow.xo + LANE_OFFSET, arrow.yo, arrow.zo));
          if (current.position.z > path.getLast().z) path.add(current.position.add(LANE_OFFSET, 0, 0));
          return current;
        });
        if (sample.stopped(previous)) {
          landed = true;
          break;
        }
        previous = sample;
        c.ticks(1);
      }
    } finally {
      arena.discard(id);
    }
    var arc = new Arc(path);
    c.check(landed && arc.end().z > Arena.FRONT.z,
        name + " reaches the floor in the open lane");
    double crossingY = arc.heightAt(Arena.FRONT.z);
    c.metric(name + "CrossingY", crossingY);
    c.check(Math.abs(crossingY - height) < .1, name + " is aimed at the intended part of the opening");
    c.label("Arrow / through portal at Y " + height);
    observe(flight, name, height, arc);
    if (name.equals("arrowHigh")) {
      c.label("Arrow / late crossing confirmation");
      observe(flight, "arrowDelayed", height, arc);
    }
  }

  // Compare heights at the same distance. The server and renderer need not sample the same tick.
  record Arc(List<Vec3> path) {
    Vec3 end() {
      return path.getLast();
    }

    double heightAt(double z) {
      var from = path.getFirst();
      for (int i = 1; i < path.size(); i++) {
        var to = path.get(i);
        if (z <= to.z) return from.y + (to.y - from.y) * (z - from.z) / (to.z - from.z);
        from = to;
      }
      return end().y;
    }
  }

  private void observe(Flight flight, String name, double height, Arc arc) {
    // Delay the spawn too, so releasing the queue at the exit can deliver two steps together.
    try (var queue = name.equals("tridentBurst") ? new InboundLag(c, 50) : null) {
      int id = launch(flight, Arena.IN, height);
      try {
        if (queue != null)
          c.await("Trident arrives", 20, () -> c.readClient(mc -> mc.level.getEntity(id) != null));
        track(name, id, arc, new FlightFrames(c, id, arc, flight.id.equals("trident")), queue);
      } finally {
        arena.discard(id);
        c.ticks(4);
      }
    }
  }

  private void track(String name, int id, Arc arc, FlightFrames frames, InboundLag queue) {
    var server = new Track(arc);
    var client = new Track(arc);
    boolean delayed = name.equals("arrowDelayed");
    try (frames; var lag = delayed ? new InboundLag(c, 0) : null) {
      if (delayed) lag.pause(true);
      for (int tick = 0; tick < 30; tick++) {
        if (!server.finished()) server.sample(c.readServer(p -> locate(p.level().getEntity(id))));
        if (!client.finished()) client.sample(c.readClient(mc -> locate(mc.level.getEntity(id))));
        if (queue != null && client.after) {
          queue.close();
          queue = null;
        }
        if (delayed && client.after && client.last.position.z > Arena.FRONT.z + .85) {
          lag.pause(false);
          delayed = false;
        }
        if (server.finished() && client.finished() && c.readClient(mc -> frames.cleared())) break;
        c.ticks(1);
      }
    }
    c.metric(name + "MaxClientStep", client.maxStep);
    c.metric(name + "MaxServerStep", server.maxStep);
    if (arc != null) {
      server.verify(c, name + "Server", 1e-6);
      client.verify(c, name + "Client", .01);
    }
    frames.verify(name);
    c.expect(server.finished() && client.finished(), name + " exits on both sides of the connection");
    c.expect(client.before && client.after && server.before && server.after,
        name + " observed before and after the crossing");
  }

  private record Sample(int tick, Vec3 position) {
    boolean stopped(Sample previous) {
      return previous != null && tick > previous.tick && position.distanceToSqr(previous.position) < 1e-10
          && Math.abs(position.y - 80) < .06;
    }
  }

  private static Sample locate(Entity entity) {
    if (entity == null || !entity.isAlive()) throw new AssertionError("Projectile vanished during flight");
    return new Sample(entity.tickCount, entity.position());
  }

  // Compare adjacent samples in a single continuous coordinate system. A real portal jump
  // must disappear under this translation, while a duplicated or reversed crossing cannot.
  private static final class Track {
    final Arc arc;
    Sample last;
    boolean before, after, landed;
    double maxStep, heightError;

    Track(Arc arc) {
      this.arc = arc;
    }

    void sample(Sample sample) {
      Vec3 point = sample.position;
      boolean exited = Math.abs(point.x - Arena.OUT) < .05;
      if (exited) {
        point = point.subtract(Arena.BACK).add(Arena.FRONT);
        after = true;
      } else {
        if (after) throw new AssertionError("Projectile position reverted to the entrance");
        before = true;
      }
      if (!Double.isFinite(point.lengthSqr()) || Math.abs(point.x - Arena.IN) > .05)
        throw new AssertionError("Unexpected projectile track " + point);
      if (last != null) {
        int ticks = Math.max(1, sample.tick - last.tick);
        double step = point.distanceTo(last.position) / ticks;
        if (point.z < last.position.z - .15 || step > 1.55)
          throw new AssertionError("Projectile discontinuity " + last.position + " -> " + point);
        // Even the highest arrow retains more than .45 blocks/tick along Z until impact.
        // A late confirmation must not make it repeat a step already seen beyond the exit.
        if (arc != null && last.position.z >= Arena.FRONT.z && sample.tick > last.tick
            && point.z < Math.min(arc.end().z, last.position.z + .45 * ticks) - .01)
          throw new AssertionError("Arrow lost flight time " + last + " -> " + sample);
        maxStep = Math.max(maxStep, step);
      }
      var current = new Sample(sample.tick, point);
      if (arc != null) {
        heightError = Math.max(heightError, Math.abs(point.y - arc.heightAt(point.z)));
        landed = current.stopped(last);
      }
      last = current;
    }

    boolean finished() {
      return after && (arc != null ? landed : last.position.z > Arena.FRONT.z + .85);
    }

    void verify(Course c, String name, double impactTolerance) {
      double impactError = last.position.distanceTo(arc.end());
      c.metric(name + "HeightError", heightError);
      c.metric(name + "ImpactError", impactError);
      c.expect(heightError < .05, name + " follows the unobstructed trajectory");
      c.expect(landed && impactError < impactTolerance, name + " strikes the same point on the floor");
    }
  }
}
