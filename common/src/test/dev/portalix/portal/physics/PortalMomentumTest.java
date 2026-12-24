package dev.portalix.portal.physics;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.geometry.PortalTransform;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PortalMomentumTest {
  private static final Vec3 UP = new Vec3(0, 1, 0);
  private static final Vec3 SOUTH = new Vec3(0, 0, 1);

  private static PortalEndpoint portal(Vec3 normal, Vec3 up) {
    return new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO, normal, up, 1, 2);
  }

  @Test void slowFloorExitsPreserveTangentialVelocityButFastExitsPreserveEnergy() {
    var transform = new PortalTransform(portal(SOUTH, UP), portal(UP, SOUTH));
    var slow = PortalExitVelocity.toPlayerVelocity(transform, new Vec3(.09, .18, -.03), Vec3.ZERO,
        1.8, .08, .98);
    assertEquals(.09, slow.x, 1e-12);
    assertEquals(.18, slow.z, 1e-12);
    assertEquals(PortalExitVelocity.playerFloorExitSpeed(.08, .98), slow.y, 1e-12);
    var incoming = new Vec3(.5, .1, -2.3);
    var fast = PortalExitVelocity.toPlayerVelocity(transform, incoming, Vec3.ZERO, 1.8, .08, .98);
    assertEquals(2.3, fast.y, 1e-12);
    assertEquals(incoming.lengthSqr(), fast.lengthSqr(), 1e-12);
    var ceiling = new PortalTransform(portal(SOUTH, UP), portal(UP.scale(-1), SOUTH));
    var downward = PortalExitVelocity.toPlayerVelocity(ceiling, incoming, Vec3.ZERO, 1.8, .08, .98);
    assertEquals(-2.3, downward.y, 1e-12);
  }

  @Test void onlyMomentumRedirectedDownwardAddsToFallDistance() {
    var ceiling = new PortalTransform(portal(SOUTH, UP), portal(UP.scale(-1), SOUTH));
    var entryUp = ceiling.vector(UP);
    var downward = ceiling.vector(new Vec3(.5, -.3, -.8));
    assertEquals(4, PortalBallistics.fallDistance(0, entryUp, downward, .08), 1e-12);
    assertEquals(2, PortalBallistics.fallDistance(30, entryUp, downward, .16), 1e-12);
    assertEquals(0, PortalBallistics.fallDistance(0, entryUp, downward, 0));
    assertEquals(0, PortalBallistics.fallDistance(30, entryUp, SOUTH, .08));
    assertEquals(0, PortalBallistics.fallDistance(30, UP.scale(-1), UP, .08));
    assertEquals(7, PortalBallistics.fallDistance(7, UP, downward, .08));

    var tilted = new Vec3(0, .6, .8);
    assertEquals(6, PortalBallistics.fallDistance(10, tilted, tilted.scale(-.8), .08), 1e-12);
  }

  @Test void minimumLaunchClearsTheDesignHeightInDiscreteMinecraftTicks() {
    for (double gravity : new double[] {.02, .08, .12}) {
      for (double drag : new double[] {.98, 1}) {
        // Preserve the 1.875-block design rise with a 0.375 blocks/tick floor launch minimum.
        // In low gravity that lower bound launches higher.
        int ticks = (int) Math.ceil(Math.sqrt(2 * 1.875 / gravity));
        double min = .375, max = 2;
        for (int step = 0; step < 48; step++) {
          double initial = (min + max) / 2;
          double speed = initial, height = 0;
          for (int tick = 0; tick < ticks; tick++) {
            speed = (speed - gravity) * drag;
            height += speed;
          }
          if (height < 1.875) min = initial;
          else max = initial;
        }
        assertEquals(max, PortalExitVelocity.playerFloorExitSpeed(gravity, drag), 1e-10);
      }
    }
    assertEquals(.375, PortalExitVelocity.playerFloorExitSpeed(0, 1), 1e-12);
  }

  @Test void aBodyAndAPlayerHaveDifferentMinimumLaunchRules() {
    var motion = new Vec3(.03, .04, 0);
    var body = PortalExitVelocity.forEntity(motion, UP, .5);
    assertEquals(.5, body.length(), 1e-12);
    assertEquals(0, body.cross(motion).length(), 1e-12);
    assertEquals(new Vec3(.03, .5, 0), PortalExitVelocity.forPlayer(motion, UP, .5));
    assertEquals(UP, PortalExitVelocity.forEntity(Vec3.ZERO, UP, 1));
  }

  @Test void subTickBallisticsConserveFullDisplacementAndChooseTheInboundRoot() {
    var floor = portal(UP, SOUTH);
    var motion = new Vec3(1.2, -.75, .2);
    double gravity = .08;
    var start = new Vec3(0, .36, 0);
    double t = PortalBallistics.crossing(floor, start, motion, gravity, 0).orElseThrow();
    assertTrue(t > 0 && t < 1);
    var first = PortalBallistics.displacement(motion, gravity, 0, t);
    assertEquals(0, start.y + first.y, 1e-12);
    var rest = PortalBallistics.displacement(motion, gravity, t, 1 - t);
    assertEquals(0, motion.distanceTo(first.add(rest)), 1e-12);
    assertTrue(PortalBallistics.crossing(floor, UP, motion, gravity, 0).isEmpty());
    assertTrue(PortalBallistics.crossing(floor, start, UP, 0, 0).isEmpty());
    assertEquals(.36, PortalBallistics.crossing(floor, start, UP.scale(-1), 0, 0).orElseThrow(), 1e-12);
  }
}
