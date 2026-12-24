package dev.portalix.gametest.world;

import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.gametest.Course;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class CarryScene {
  private static Motion active;
  private static Centering centering;
  private final Arena arena;
  private final Course c;

  CarryScene(Arena arena) {
    this.arena = arena;
    c = arena.c;
  }

  void run() {
    c.startTiming("grab-drop-throw");
    try {
      orbit();
      throwSlime();
    } finally {
      c.client(mc -> active = null);
      c.stopTiming();
    }
    c.teleport(Arena.IN, 80, .5, 0, 0);
    arena.pillars();
    var pair = arena.pair();
    carryThrough(pair, false);
    carryThrough(pair, true);
  }

  private int target(String type) {
    boolean slime = type.equals("slime");
    var at = c.readServer(p -> p.position().add(0, 0, slime ? 1.17 : 1.5));
    int id = arena.spawn(type, at, entity -> {
      if (slime) {
        // Spawned directly, without natural spawn finalization, the slime defaults to size one.
        if (entity.getBbWidth() > .6) throw new AssertionError("Expected a size-one slime");
        ((Mob) entity).setHealth(1);
      }
    });
    c.aim(at.add(0, slime ? .28 : 1.2, 0), 7);
    c.ticks(2);
    return id;
  }

  private void grab(int id) {
    c.command(GunCommand.TOGGLE_GRAB);
    binding(id);
  }

  private void binding(int expected) {
    c.await("Carry target synchronized to " + expected, 60, () ->
        c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()) == expected)
            && c.readClient(mc -> CarryBindings.heldEntityId(mc.level, mc.player.getId()) == expected));
  }

  private void orbit() {
    c.label("Hold, circle and release");
    int id = target("armor_stand");
    var pickup = watch(id, .55);
    grab(id);
    c.look(0, 8, 6);
    c.await("Stand reaches the hold point", 20, () -> c.readClient(mc ->
        pickup.center != null && pickup.error < .2));
    pickup.verify(c, "grab");
    c.metric("grabRetreat", pickup.retreat);
    c.expect(pickup.retreat < .08, "Stand moves towards the hold point without snapping back");
    circle(id);
    var drop = watch(id, .4);
    var start = c.readServer(p -> p.level().getEntity(id).position());
    c.command(GunCommand.FIRE_ORANGE);
    c.look(18, 8, 4);
    binding(-1);
    c.await("Stand settles after right click", 30, () -> c.readServer(p -> {
      var entity = p.level().getEntity(id);
      return entity != null && entity.onGround();
    }));
    var end = c.readServer(p -> p.level().getEntity(id).position());
    c.check(Math.hypot(start.x - end.x, start.z - end.z) < .35, "Right click does not throw");
    c.await("Client sees the stand touch the floor", 20, () -> c.readClient(mc ->
        drop.center != null && Math.abs(drop.height) < .05));
    c.ticks(6);
    drop.verify(c, "drop");
    c.metric("dropRebound", drop.rebound);
    c.metric("dropDrift", drop.drift);
    c.expect(drop.drift < .15, "Turning after release does not drag the stand sideways");
    c.expect(drop.peak > .2 && Math.abs(drop.height) < .05 && drop.rebound < .08,
        "Released stand settles visibly on the floor (peak " + drop.peak + ", final " + drop.height
            + ", rebound " + drop.rebound + ")");
    arena.discard(id);
  }

  private Motion watch(int id, double speed) {
    return c.readClient(mc -> active = new Motion(id, speed));
  }

  public static void rendered(Entity entity, float partial, Vec3 point) {
    var approach = centering;
    if (approach != null && entity.getId() == approach.id && point != null)
      approach.sample(point, entity.tickCount + (double) partial);
    var probe = active;
    if (probe == null || entity.getId() != probe.id) return;
    // Include the handoff to vanilla interpolation after the last carry snapshot.
    if (point == null) {
      var previous = new Vec3(entity.xOld, entity.yOld, entity.zOld);
      point = previous.lerp(entity.position(), partial).add(0, entity.getBbHeight() * .5, 0);
    }
    probe.sample(entity, point, entity.tickCount + (double) partial);
  }

  public static void particle(boolean poof, double x, double y, double z) {
    var probe = active;
    // Only the thrown slime can emit these particles in the isolated arena. Its AI
    // can move it laterally in flight, so the launch line cannot identify the splash.
    if (probe == null) return;
    if (poof) {
      probe.deathParticles++;
      probe.deathParticleHeight += y;
    } else probe.landingParticles.add(new Vec3(x, y, z));
  }

  private void circle(int stand) {
    // The orbit peaks at 180*pi/100 degrees per tick, about .21 blocks per tick.
    var orbit = watch(stand, .27);
    c.motion(100, t -> new Course.Pose(180 * (1 - Math.cos(Math.PI * t)), 8), () -> {
      for (int heading : new int[]{90, 180, 270, 360}) {
        c.await("Reached " + heading + " degrees", 110, () -> c.readClient(mc -> mc.player.getYRot() >= heading - .05));
        double visual = c.readClient(mc -> orbit.error);
        double server = c.readServer(p -> p.level().getEntity(stand).getBoundingBox().getCenter()
            .distanceTo(CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle())));
        c.metric("orbitVisualError" + heading, visual);
        c.metric("orbitServerError" + heading, server);
        c.expect(visual < 1 && server < 1, "Stand follows the muzzle at " + heading + " degrees"
            + " (visual error " + visual + ", server error " + server + ")");
      }
    });
    c.ticks(6);
    orbit.verify(c, "orbit");
    c.metric("orbitMaxVisualError", orbit.maxError);
    c.metric("orbitReverseDegrees", orbit.reverse);
    c.expect(orbit.maxError < .5 && orbit.reverse < 2,
        "Stand stays within one stand width of the moving hold point without reversing");
  }

  private void throwSlime() {
    c.label("Throw a small slime");
    int id = target("slime");
    grab(id);
    c.look(0, 0, 7);
    c.server(p -> ((Mob) p.level().getEntity(id)).setNoAi(false));
    c.motion(15, t -> new Course.Pose(0, -89 * (.5 - .5 * Math.cos(Math.PI * t))));
    var flight = watch(id, 1.9);
    c.command(GunCommand.FIRE_BLUE);
    c.await("Slime launched by server", 20, () ->
        c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()) < 0));
    var velocity = c.readServer(p -> p.level().getEntity(id).getDeltaMovement());
    c.metric("throwVerticalSpeed", velocity.y);
    c.check(velocity.y > .85, "Left click launches the slime upwards");
    // Turn near the zenith, then tilt towards the landing zone on a fixed schedule.
    // The camera never consumes a slime position, even on a delayed connection.
    c.motion(34, t -> {
      double yaw = 90 * (1 - Math.cos(Math.PI * Math.min(1, t * 2.5)));
      double tilt = Math.max(0, (t - .50) / .50);
      return new Course.Pose(yaw, -89 + 96 * tilt * tilt * (3 - 2 * tilt));
    }, () -> {
      binding(-1);
      c.await("Turned away from launch direction", 20, () -> c.readClient(mc -> mc.player.getYRot() > 179));
      c.keys("back");
      try {
        observeLanding(id, flight);
      } finally {
        c.keys();
      }
    });
    c.await("Client renders the dying slime", 30, () -> c.readClient(mc -> flight.dying));
    c.await("Slime disappears in a puff of smoke", 40, () -> c.readClient(mc -> flight.deathParticles > 0));
    flight.verify(c, "throw");
    // The landing ring is emitted at the feet. Vanilla scatters the death cloud around the body.
    double cloud = flight.deathParticleHeight / flight.deathParticles - flight.impact.y;
    double height = 0, radius = 0;
    for (var particle : flight.landingParticles) {
      height = Math.max(height, Math.abs(particle.y - flight.impact.y));
      radius = Math.max(radius, particle.subtract(flight.impact).horizontalDistance());
    }
    c.metric("slimeLandingParticles", flight.landingParticles.size());
    c.metric("slimeLandingParticleHeight", height);
    c.metric("slimeLandingParticleRadius", radius);
    c.metric("slimeDeathParticles", flight.deathParticles);
    c.metric("slimeDeathParticleHeight", cloud);
    c.expect(!flight.landingParticles.isEmpty() && height < .08 && radius < .6,
        "Slime landing particles appear at the point of impact");
    c.expect(cloud > -.2 && cloud < .8, "Death particles surround the grounded slime");
    c.metric("throwVisualHeight", flight.peak);
    c.metric("throwDeathHeight", flight.deathHeight);
    c.metric("throwRebound", flight.rebound);
    c.expect(flight.peak > 6 && flight.rebound < .15, "Client sees a single arc without a second launch");
    c.expect(Math.abs(flight.deathHeight) < .25 && Math.abs(flight.height) < .05,
        "Slime dies at floor level on the client");
    arena.discard(id);
  }

  private void observeLanding(int id, Motion motion) {
    double peak = 0;
    for (int step = 0; step < 50; step++) {
      var flight = c.readServer(p -> {
        var slime = (Mob) p.level().getEntity(id);
        if (slime == null) throw new AssertionError("Slime despawned before death was observed");
        return new Flight(slime.position(), slime.isDeadOrDying());
      });
      peak = Math.max(peak, flight.position.y - 80);
      if (step == 16) c.keys();
      c.ticks(1);
      if (flight.died) {
        c.check(Math.abs(flight.position.y - 80) < .05, "Slime reached the floor before dying");
        motion.impact = flight.position;
        break;
      }
    }
    c.metric("throwHeight", peak);
    c.check(peak > 6 && motion.impact != null, "Small slime dies on landing after a high throw");
  }

  private record Flight(Vec3 position, boolean died) {}

  private static final class Motion {
    final int id;
    final double speed;
    Vec3 center;
    String jump;
    int samples;
    double previousTime, largestStep, excess;
    double farthest, retreat, startX, drift;
    double error, maxError, heading, reverse;
    double height, peak, low, rebound, deathHeight;
    Vec3 impact;
    final ArrayList<Vec3> landingParticles = new ArrayList<>();
    int deathParticles;
    double deathParticleHeight;
    boolean dying;

    Motion(int id, double speed) {
      this.id = id;
      this.speed = speed;
    }

    void sample(Entity entity, Vec3 point, double time) {
      if (center != null) {
        if (time == previousTime && point.equals(center)) return;
        double step = point.distanceTo(center);
        largestStep = Math.max(largestStep, step);
        // A slow frame spans more of the trajectory. An instantaneous correction does not.
        double extra = step - speed * (time - previousTime);
        if (extra > excess) {
          excess = extra;
          jump = center + " -> " + point + " in " + (time - previousTime) + " ticks";
        }
      }
      center = point;
      previousTime = time;
      samples++;

      if (samples == 1) startX = point.x;
      drift = Math.max(drift, Math.abs(point.x - startX));
      farthest = Math.max(farthest, point.z);
      retreat = Math.max(retreat, farthest - point.z);

      var player = Minecraft.getInstance().player;
      var eye = player.getEyePosition();
      error = point.distanceTo(CarryAnchor.holdPosition(eye, player.getLookAngle()));
      maxError = Math.max(maxError, error);
      double angle = Math.toDegrees(Math.atan2(eye.x - point.x, point.z - eye.z));
      double yaw = player.getYRot();
      double unwrapped = yaw + Mth.wrapDegrees(angle - yaw);
      heading = Math.max(heading, unwrapped);
      reverse = Math.max(reverse, heading - unwrapped);

      height = point.y - entity.getBbHeight() * .5 - 80;
      // A dip bounded by two higher points is a rollback even below the previous peak.
      if (samples > 1) rebound = Math.max(rebound, Math.min(peak, height) - low);
      low = samples == 1 || height > peak ? height : Math.min(low, height);
      peak = Math.max(peak, height);
      if (!dying && entity instanceof Mob mob && mob.isDeadOrDying()) {
        dying = true;
        deathHeight = height;
      }
    }

    void verify(Course c, String name) {
      c.client(mc -> active = null);
      c.metric(name + "Samples", samples);
      c.metric(name + "LargestStep", largestStep);
      c.metric(name + "ExcessStep", excess);
      if (excess >= .1) c.metric(name + "Jump", jump);
      c.expect(samples > 1 && excess < .1, "Continuous rendered motion during " + name);
    }
  }

  private static final class Centering {
    final int id;
    final double origin, destination;
    double offset, previousTime, largestStep, excess;
    boolean outside, crossed;

    Centering(int id, PortalLink link) {
      this.id = id;
      origin = link.entrance().endpoint().center().x;
      destination = link.exit().endpoint().center().x;
    }

    void sample(Vec3 point, double time) {
      if (crossed) return;
      crossed = Math.abs(point.x - destination) < Math.abs(point.x - origin);
      // Both openings face along Z. Subtract the portal translation before measuring
      // the sideways step, including the frame that first shows the stand at the exit.
      double next = point.x - (crossed ? destination : origin);
      if (outside) {
        double step = Math.abs(offset - next);
        largestStep = Math.max(largestStep, step);
        excess = Math.max(excess, step - .1 * (time - previousTime));
      }
      if (!crossed && next > .25) outside = true;
      offset = next;
      previousTime = time;
    }
  }

  private Centering approach(int id, PortalLink link) {
    var probe = c.readClient(mc -> centering = new Centering(id, link));
    c.await("Client sees the stand offset beyond the jamb", 20, () -> c.readClient(mc -> probe.outside));
    return probe;
  }

  private void verifyCentering(Centering probe, String name) {
    c.await("Client sees the stand cross the opening", 30, () -> c.readClient(mc -> probe.crossed));
    c.client(mc -> centering = null);
    c.metric(name + "CenteringStep", probe.largestStep);
    c.metric(name + "CenteringExcess", probe.excess);
    c.expect(probe.excess < .025, "Stand moves into the opening without snapping sideways");
  }

  private void carryThrough(PortalLink pair, boolean offset) {
    c.teleport(Arena.IN, 80, offset ? 2.5 : .5, 0, 0);
    c.label(offset ? "Carry / off-center approach" : "Carry / straight approach");
    c.startTiming(offset ? "carry-offset" : "carry-straight");
    try {
      int id = target("armor_stand");
      grab(id);
      c.look(0, 14, 5);
      if (offset) {
        c.look(-10, 14, 5);
        c.await("Uncorrected stand would clip the jamb", 20, () -> c.readServer(p -> {
          var stand = p.level().getEntity(id);
          return stand.getX() - Arena.IN > .25 && stand.getZ() < Arena.FRONT.z;
        }));
        var approach = approach(id, pair);
        long ownerSequence = c.readServer(p -> EntityPortalState.of(p).crossingSequence());
        c.keys("forward", "shift");
        c.await("Stand moves through before owner", 45, () -> crossed(id, pair));
        verifyCentering(approach, "forward");
        c.check(c.readServer(p -> EntityPortalState.of(p).crossingSequence() == ownerSequence
            && p.getZ() < Arena.FRONT.z), "Owner is still in front of the entrance when the stand crosses");
        c.look(0, 14, 3);
      }
      c.keys("forward");
      through(id, pair);
      c.await("Player clears exit", 25, () -> c.readClient(mc -> mc.player.getZ() > -2.8));
      c.keys("back");
      if (offset) offsetReturn(id, pair);
      through(id, pair.inverse());
      c.keys();
      binding(id);
      c.command(GunCommand.FIRE_ORANGE);
      binding(-1);
      c.ticks(6);
      arena.discard(id);
    } finally {
      c.client(mc -> centering = null);
      c.keys();
      c.stopTiming();
    }
  }

  private void offsetReturn(int id, PortalLink pair) {
    c.label("Carry / pull an off-center stand back through the exit");
    c.await("Owner returned first, still holding the remote stand", 40, () -> c.readServer(p -> {
      var last = EntityPortalState.of(p).lastCrossing();
      var entity = p.level().getEntity(id);
      return last != null && last.link().equals(pair.inverse()) && p.getZ() < Arena.FRONT.z
          && CarryBindings.heldEntityId(p.level(), p.getId()) == id && !CarryBindings.route(entity).isEmpty();
    }));
    c.keys();
    c.look(-10, 14, 5);
    c.await("Stand held through the exit would clip the jamb", 20, () -> c.readServer(p -> {
      var entity = p.level().getEntity(id);
      return entity.getZ() > Arena.BACK.z && entity.getX() - Arena.OUT > .25
          && !CarryBindings.route(entity).isEmpty();
    }));
    var approach = approach(id, pair.inverse());
    c.keys("back", "shift");
    c.await("Stand follows the owner back through the exit", 50, () -> crossed(id, pair.inverse()));
    verifyCentering(approach, "return");
    c.keys();
  }

  private boolean crossed(int id, PortalLink expected) {
    return c.readServer(p -> {
      var last = EntityPortalState.of(p.level().getEntity(id)).lastCrossing();
      return last != null && last.link().equals(expected);
    });
  }

  private void through(int id, PortalLink expected) {
    c.await("Owner and stand traverse the same portal", 70, () -> crossed(id, expected)
        && c.readServer(p -> {
          var last = EntityPortalState.of(p).lastCrossing();
          return last != null && last.link().equals(expected)
              && CarryBindings.heldEntityId(p.level(), p.getId()) == id
              && CarryBindings.route(p.level().getEntity(id)).isEmpty();
        }));
    var crossing = c.readServer(p -> EntityPortalState.of(p.level().getEntity(id)).lastCrossing());
    var center = expected.entrance().endpoint().center();
    c.check(Math.abs(crossing.beforeFeet().x - center.x) <= .251,
        "Armor stand fits horizontally at the portal plane");
    c.await("Client sees the carried stand emerge", 25, () -> c.readClient(mc ->
        Math.abs(mc.player.getX() - expected.exit().endpoint().center().x) < .5
            && Math.abs(mc.level.getEntity(id).getX() - mc.player.getX()) < .6));
  }
}
