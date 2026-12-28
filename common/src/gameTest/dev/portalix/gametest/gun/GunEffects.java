package dev.portalix.gametest.gun;

import static dev.portalix.network.gun.GunCommand.*;
import static dev.portalix.gametest.gun.GunScenes.*;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.network.gun.GunShotPayload;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class GunEffects {
  private static final double WALL_DISTANCE = 3.5;
  private enum View {
    PRIMARY("primary", "Single portal / LMB", PortalColor.BLUE.mask()),
    SECONDARY("secondary", "Single portal / RMB", PortalColor.ORANGE.mask()),
    LINKED("linked", "Linked portals / LMB + RMB", PortalColor.BLUE.mask() | PortalColor.ORANGE.mask());

    final String name, label;
    final int mask;

    View(String name, String label, int mask) {
      this.name = name;
      this.label = label;
      this.mask = mask;
    }
  }

  private GunEffects() {}

  static void beams(Course c, GunProbe probe) {
    // Just over one projectile step so the beam lasts two ticks and sparks remain resolvable.
    int grating = Z + 26;
    platform(c, 2, 29, BLACK_CONCRETE);
    var bars = new BlockPos(X, Y, grating);
    c.server(p -> {
      p.level().setBlockAndUpdate(bars, Blocks.IRON_BARS.defaultBlockState());
      box(p.level(), BLACK_CONCRETE, X - 2, Y, Z + 29, X + 2, Y + 3, Z + 29);
    });
    c.await("Single grating and black backstop loaded", 100, () -> c.readClient(mc ->
        mc.level.getBlockState(bars).is(Blocks.IRON_BARS)
            && mc.level.getBlockState(new BlockPos(X, Y + 1, Z + 29)).is(BLACK_CONCRETE)));
    c.aim(Vec3.atCenterOf(bars), 5);
    var gun = equip(c, c.variant());
    probe.hideHud = true;
    recordBeams(c, probe, gun, grating, false);

    c.server(p -> {
      var server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
          "time set day");
      box(p.level(), Blocks.QUARTZ_BLOCK, X - 2, Y - 1, Z - 2, X + 2, Y - 1, Z + 29);
      box(p.level(), Blocks.QUARTZ_BLOCK, X - 2, Y, Z + 29, X + 2, Y + 3, Z + 29);
    });
    c.await("Sunlit quartz behind the beam", 100, () -> GunPixels.brightLane(c.frame()));
    recordBeams(c, probe, gun, grating, true);
  }

  private static void recordBeams(Course c, GunProbe probe, UUID gun, int grating, boolean daylight) {
    c.startTiming(daylight ? "day-beam" : "beam");
    try {
      var before = c.frame();
      int x = before.getWidth() / 2, y = before.getHeight() / 2;
      int shots = daylight ? 1 : 3;
      for (boolean secondary : new boolean[]{false, true}) {
        String name = secondary ? "secondary" : "primary";
        if (daylight) name = "day-" + name;
        c.label((secondary ? "Secondary beam" : "Primary beam") + (daylight ? " in daylight" : " at night"));
        var first = new ShotFrames(before);
        probe.resetLights();
        for (int i = 0; i < shots; i++) {
          int start = c.readClient(mc -> mc.player.tickCount);
          c.command(secondary ? FIRE_ORANGE : FIRE_BLUE);
          if (i == 0) {
            // A slow frame can contain both the tail of the beam and the first sparks.
            // Start on the input frame and score both effects throughout the same interval.
            do {
              first.accept(c.frame());
            } while (c.readClient(mc -> mc.player.tickCount) < start + 7);
          }
          c.await("Shot received", 20, () -> !probe.shots.isEmpty());
          var shot = probe.shots.remove();
          c.check(shot.orange() == secondary && shot.variant() == c.variant()
              && shot.endKind() == GunShotPayload.End.BLOCK
              && Math.abs(shot.end().z - (grating + .5)) < .6, name + " reached the grating");
          c.await("Impact received", 20, () -> !probe.impacts.isEmpty());
          var hit = probe.impacts.remove();
          c.check(hit.sequence() == shot.sequence() && !hit.placed() && hit.variant() == shot.variant()
              && hit.orange() == secondary && hit.position().distanceTo(shot.end()) < .001,
              name + " particles belong to the rejected shot");
          if (i == 0) first.accept(c.frame());
          int remaining = start + 10 - c.readClient(mc -> mc.player.tickCount);
          if (remaining > 0) c.ticks(remaining);
        }
        c.save(name + "-beam", first.beam);
        c.metric(name + "ImpactInBeam", first.impact == first.beam);
        if (first.impact != first.beam) c.save(name + "-impact", first.impact);
        if (first.combined != null && first.combined != first.beam && first.combined != first.impact)
          c.save(name + "-combined", first.combined);
        c.save(name + "-indicator", first.beam.getSubimage(x, y - 80, x, y + 80));
        c.metric(name + "BeamRows", first.rows);
        c.metric(name + "SparkPixels", first.sparks);
        c.check(first.rows > 12 && first.sparks > 3, "Visible " + name + " beam and impact sparks");
        c.check(probe.saw(c.variant().indicatorColor(secondary)), "Correct " + name + " gun indicator");
        mask(c, gun, 0);
      }
      c.ticks(15);
    } finally {
      probe.indicatorMask = 0;
      c.stopTiming();
    }
  }

  private static final class ShotFrames {
    private final BufferedImage before;
    private BufferedImage beam, impact, combined;
    private int rows = -1, sparks = -1, overlap;

    ShotFrames(BufferedImage before) {
      this.before = before;
    }

    void accept(BufferedImage frame) {
      int length = GunPixels.beamRows(before, frame);
      int particles = GunPixels.sparks(before, frame);
      if (length > rows) {
        rows = length;
        beam = frame;
      }
      if (particles > sparks) {
        sparks = particles;
        impact = frame;
      }
      int both = Math.min(length, particles);
      if (both > overlap) {
        overlap = both;
        combined = frame;
      }
    }
  }

  static void surfaces(Course c, GunProbe probe) {
    platform(c, 6, 5, Blocks.SMOOTH_STONE);
    c.server(p -> box(p.level(), Blocks.POLISHED_ANDESITE, X - 2, Y, Z + 4, X + 2, Y + 2, Z + 4));
    c.await("Shader wall in view with empty hands", 100, () -> c.readClient(mc ->
        mc.player.getMainHandItem().isEmpty() && mc.level.getBlockState(
            new BlockPos(X, Y, Z + 4)).is(Blocks.POLISHED_ANDESITE)));
    probe.hideHud = true;
    var gun = UUID.randomUUID();
    var center = new Vec3(X + .5, Y + 1, Z + 4);
    for (var view : View.values()) {
      String name = view.name;
      c.label(view.label);
      probe.layer = GunProbe.Layer.COMBINED;
      c.teleport(center.x, Y, center.z - WALL_DISTANCE, 0, 0);
      c.aim(center, 4);
      var blank = c.frame();
      c.startTiming(name);
      try {
        open(c, gun, center, view);
        c.ticks(10);
        inspect(c, center, view == View.LINKED);
        c.server(p -> Portals.registry().clear(gun));
        mask(c, gun, 0);
        c.ticks(25);
      } finally {
        c.keys();
        c.stopTiming();
      }
      c.aim(center, 4);
      open(c, gun, center, view);
      c.ticks(24);
      var combined = layer(c, probe, GunProbe.Layer.COMBINED, name + "-combined");
      var surface = layer(c, probe, GunProbe.Layer.SURFACE, name + "-surface");
      var particles = layer(c, probe, GunProbe.Layer.PARTICLES, name + "-particles");
      var crop = new Rectangle(475, 180, 874, 520);
      int rim = GunPixels.changes(blank, surface, crop);
      int sparks = GunPixels.changes(blank, particles, crop);
      c.metric(name + "SurfacePixels", rim);
      c.metric(name + "ParticlePixels", sparks);
      c.check(rim > 400 && sparks > 10 && GunPixels.changes(surface, particles, crop) > 300
          && GunPixels.changes(combined, surface, crop) > 10, "Separate surface and particle layers: " + name);
      if (view == View.LINKED) {
        double depth = c.readClient(mc -> mc.player.getEyePosition().distanceTo(center));
        double fov = c.readClient(mc -> Math.toRadians(mc.options.fov().get()));
        int offset = (int) Math.round(surface.getHeight() / (2 * depth * Math.tan(fov / 2)));
        c.check(GunPixels.blackCenter(surface, -offset) && GunPixels.blackCenter(surface, offset),
            "Both remote views are replaced by a black background");
      }
      probe.layer = GunProbe.Layer.COMBINED;
      c.server(p -> Portals.registry().clear(gun));
      mask(c, gun, 0);
      c.ticks(24);
    }
    // Offset the radial wave from the seam so displacement crosses it.
    refraction(c, gun, center.add(0, .35, 0));
  }

  private static void refraction(Course c, UUID gun, Vec3 center) {
    c.label("Closing wave behind stained glass");
    // A horizontal seam on the wall crosses the vertical edge of the foreground glass.
    // The wave should displace the seam on both sides without moving the glass edge.
    c.teleport(center.x + .9, Y, center.z - WALL_DISTANCE, 0, 0);
    c.aim(center, 4);
    try {
      c.server(p -> {
        box(p.level(), BLACK_CONCRETE, X - 2, Y, Z + 4, X + 2, Y, Z + 4);
        box(p.level(), Blocks.SEA_LANTERN, X - 1, Y + 3, Z + 2, X + 1, Y + 3, Z + 2);
        box(p.level(), LIME_STAINED_GLASS, X, Y, Z + 2, X, Y + 2, Z + 2);
      });
      var area = new Rectangle(770, 350, 284, 326);
      c.await("Green glass in front of the wall", 100, () -> GunPixels.greenGlass(c.frame(), area) > 400);
      var blank = c.frame();
      c.save("refraction-background", blank);
      c.startTiming("refraction");
      try {
        open(c, gun, center, View.PRIMARY);
        c.ticks(20);
        var portal = c.frame();
        c.check(GunPixels.changes(blank, portal, area) > 400 && GunPixels.greenGlass(portal, area) > 400,
            "Portal and glass visible together");
        c.server(p -> Portals.registry().clear(gun));
        mask(c, gun, 0);
        c.ticks(25);
      } finally {
        c.stopTiming();
      }
    } finally {
      c.server(p -> {
        Portals.registry().clear(gun);
        box(p.level(), Blocks.AIR, X - 1, Y, Z + 2, X + 1, Y + 3, Z + 2);
        box(p.level(), Blocks.POLISHED_ANDESITE, X - 2, Y, Z + 4, X + 2, Y, Z + 4);
      });
    }
  }

  private static BufferedImage layer(Course c, GunProbe probe, GunProbe.Layer layer, String name) {
    probe.layer = layer;
    c.ticks(3);
    var image = c.frame();
    c.save(name, image);
    return image;
  }

  private static void inspect(Course c, Vec3 center, boolean pair) {
    double eye = c.readClient(mc -> mc.player.getEyeY());
    double radius = pair ? 2.65 : 1.95;
    // Ease in from the reference view, sweep both sides in one continuous arc, then pull out.
    c.motion(320, t -> {
      double approach = Math.min(1, Math.min(t, 1 - t) * 6);
      double blend = .5 - .5 * Math.cos(Math.PI * approach);
      double distance = WALL_DISTANCE + (radius - WALL_DISTANCE) * blend;
      double angle = Math.toRadians(74) * Math.sin(2 * Math.PI * t) * blend;
      var feet = new Vec3(center.x + distance * Math.sin(angle), Y, center.z - distance * Math.cos(angle));
      return new Course.Pose(Math.toDegrees(angle), Math.toDegrees(Math.atan2(eye - center.y, distance)), feet);
    }, () -> {
      for (int side : new int[]{1, -1}) {
        c.await("Inspected portal from side " + side, 200, () -> c.readClient(mc -> {
          var p = mc.player;
          var view = center.subtract(p.getEyePosition());
          return side * p.getYRot() > 70 && view.horizontalDistance() < radius + .05
              && p.getLookAngle().dot(view.normalize()) > .998;
        }));
      }
    });
    c.check(c.readClient(mc -> mc.player.position().distanceTo(new Vec3(center.x, Y, center.z - WALL_DISTANCE)) < .05),
        "Inspection returned to the reference viewpoint");
  }

  private static void open(Course c, UUID gun, Vec3 center, View view) {
    c.server(p -> {
      for (var color : PortalColor.values()) {
        if ((view.mask & color.mask()) == 0) continue;
        // The camera faces +Z, so +X is on the left of the frame.
        var at = view == View.LINKED ? center.add(color == PortalColor.BLUE ? 1 : -1, 0, 0) : center;
        var endpoint = new PortalEndpoint(Level.OVERWORLD, at, new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
        if (!Portals.registry().apply(p, gun, color, endpoint, c.variant(), p::isAlive))
          throw new AssertionError("Server could not place " + color);
      }
    });
    mask(c, gun, view.mask);
  }
}
