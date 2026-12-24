package dev.portalix.gametest.movement;

import static dev.portalix.gametest.movement.Stage.*;

import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.gametest.Course;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class CameraMotion {
  private CameraMotion() {}

  static void orbit(Course c) {
    int x = X + 16;
    c.server(player -> {
      var level = player.level();
      platform(level, x, Y);
      platform(level, FAR, Y);
      fill(level, Blocks.GOLD_BLOCK, x - 2, Y - 6, Z - 5, x + 2, Y - 6, Z);
    });
    c.teleport(x + .5, Y, Z - 2.5, 0, 6);
    var link = install(c, wall(x, Y), wall(FAR, Y));
    try {
      ready(c, link);
      measure(c, "front-orbit", "Third-person orbit and free fall", () -> {
        c.client(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        var trace = new CameraTrace(c, link);
        try (trace) {
          c.await("third-person camera reached remote pillar", 90, () ->
              c.readClient(mc -> MinecraftCamera.position(mc).x > FAR - 5 && mc.player.getX() < x + 1));
          c.photo("orbit-remote");
          c.motion(112, t -> {
            double phase = t * t * (3 - 2 * t);
            return new Course.Pose(60 * Math.sin(2 * Math.PI * phase), 6);
          }, () -> {
            for (int side : new int[]{1, -1})
              c.await("Orbit reached " + side * 60 + " degrees", 70, () ->
                  c.readClient(mc -> side * mc.player.getYRot() > 59));
          });
          c.await("camera passed through entrance again", 50,
              () -> c.readClient(mc -> MinecraftCamera.position(mc).x > FAR - 5));
          c.server(player -> player.level().setBlockAndUpdate(
              new BlockPos(x, Y - 1, Z - 3), Blocks.AIR.defaultBlockState()));
          c.await("player landed on lower platform", 60, () ->
              c.readClient(mc -> mc.player.onGround() && Math.abs(mc.player.getY() - (Y - 5)) < .01));
          c.ticks(5);
          c.check(c.readClient(mc -> MinecraftCamera.position(mc).y < Y - 1
              && MinecraftCamera.position(mc).distanceTo(mc.player.getEyePosition()) <= 4.6),
              "Third-person camera followed player out of the portal");
          c.photo("orbit-landing");
        }
        trace.report("orbit");
      });
    } finally {
      c.client(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      reset(c, link);
    }
  }

  static void orientation(Course c) {
    int x = X + 96, exit = x + 32;
    c.server(player -> platform(player.level(), x, Y));
    for (int turn = 0; turn < 4; turn++) {
      Vec3 up = switch (turn) {
        case 0 -> NORTH;
        case 1 -> new Vec3(1, 0, 0);
        case 2 -> new Vec3(0, 0, 1);
        default -> new Vec3(-1, 0, 0);
      };
      for (boolean ceiling : new boolean[] {false, true}) {
        float yaw = new float[] {0, 35, -45, 15}[turn];
        float pitch = new float[] {0, -32, 25, 53}[turn];
        String name = (ceiling ? "ceiling-" : "floor-") + turn;
        c.teleport(x + .5, Y, Z - 1.05, yaw, pitch);
        c.server(p -> platform(p.level(), exit, Y));
        var link = install(c, wall(x, Y), horizontal(exit, ceiling ? Y + 4 : Y, ceiling, up));
        try {
          ready(c, link);
          measure(c, name, "Wall to " + (ceiling ? "ceiling" : "floor"), () -> {
            var trace = new CameraTrace(c, link);
            try (trace) {
              c.ticks(5);
              launch(c, new Vec3(0, 0, .77));
              crossed(c, link, 45);
              // Leave the floor aperture before returning to ground level.
              c.keys("right");
              c.ticks(10);
              c.keys();
              confirmed(c, link);
              awaitLanding(c);
              c.check(c.readClient(mc -> Math.abs(mc.player.getX() - exit) < 8 && mc.player.getY() >= Y - .1),
                  "Player landed on the exit platform");
            }
            trace.report(name);
            trace.noSpin();
          });
        } finally {
          reset(c, link);
        }
      }
    }
    roll(c, x, exit);
  }

  private static void awaitLanding(Course c) {
    // At 90 degrees FOV a 5 mm eye offset projects to less than one pixel at three blocks.
    // The controller remains active long after this point as the residual correction decays.
    double eyeTolerance = .005;
    c.await("Camera settled at the player's eyes after landing", 100, () -> c.readClient(mc -> {
      var p = mc.player;
      if (!p.onGround() || MinecraftCamera.position(mc).distanceTo(p.getEyePosition()) > eyeTolerance) return false;
      var expected = PortalLookAngles.rotation(p.getYRot(), p.getXRot());
      return Math.abs(MinecraftRenderAccess.camera(mc).rotation().dot(expected)) > .999999;
    }));
  }

  private static void roll(Course c, int x, int exit) {
    var ledge = new BlockPos(x, Y + 5, Z - 1);
    c.server(p -> {
      platform(p.level(), x, Y);
      platform(p.level(), exit, Y);
      fill(p.level(), Blocks.OAK_PLANKS, exit - 3, Y - 1, Z - 32, exit + 3, Y - 1, Z - 1);
      p.level().setBlockAndUpdate(ledge, Blocks.GLASS.defaultBlockState());
    });
    c.teleport(x + .5, Y + 6, Z - .04, 0, 87);
    // Looking south into a north-oriented floor maps camera up to down at the wall.
    var link = install(c, horizontal(x, Y, false, NORTH), wall(exit, Y + 3));
    try {
      ready(c, link);
      measure(c, "floor-roll", "Floor to wall - half roll", () -> {
        var trace = new CameraTrace(c, link);
        try (trace) {
          c.ticks(8);
          c.server(p -> p.level().setBlockAndUpdate(ledge, Blocks.AIR.defaultBlockState()));
          crossed(c, link, 60);
          confirmed(c, link);
          awaitLanding(c);
        }
        trace.report("floor-roll");
        trace.noSpin();
        trace.halfRoll();
      });
    } finally {
      reset(c, link);
    }
  }
}
