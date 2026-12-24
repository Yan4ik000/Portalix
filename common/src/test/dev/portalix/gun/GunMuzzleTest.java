package dev.portalix.gun;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class GunMuzzleTest {
  private static final Vec3 EYE = new Vec3(37, 97.62, -153);
  private static final double EPS = 1e-6;

  @Test void swappingHandsOnlyMirrorsTheLateralOffset() {
    var look = new Vec3(3, -4, 0).normalize();
    var right = GunMuzzle.position(EYE, look, -90, false);
    var left = GunMuzzle.position(EYE, look, -90, true);
    assertEquals(0, right.subtract(left).distanceTo(new Vec3(0, 0, .70)), EPS);
    var middle = right.add(left).scale(.5).subtract(EYE);
    assertEquals(2.0 / 3, middle.dot(look), EPS);
    assertEquals(-.36, middle.dot(new Vec3(.8, .6, 0)), EPS);
  }

  @Test void lookingStraightUpOrDownUsesYawToKeepTheCorrectHand() {
    for (int pitch : new int[]{-1, 1}) {
      var look = new Vec3(0, pitch, 0);
      var south = GunMuzzle.position(EYE, look, 0, false).subtract(EYE);
      var west = GunMuzzle.position(EYE, look, 90, false).subtract(EYE);
      assertEquals(-.35, south.x, EPS);
      assertEquals(.36 * pitch, south.z, EPS);
      assertEquals(-.35, west.z, EPS);
      assertEquals(-.36 * pitch, west.x, EPS);
      assertEquals(2.0 * pitch / 3, west.y, EPS);
    }
  }

  @Test void impactsUseTheFirstTickThatReachesTheTarget() {
    assertEquals(1, GunFireTiming.shotTravelTicks(0));
    for (int tick : new int[]{1, 2, 4, 128}) {
      double boundary = tick * 24.0;
      assertEquals(tick, GunFireTiming.shotTravelTicks(Math.nextDown(boundary)));
      assertEquals(tick, GunFireTiming.shotTravelTicks(boundary));
      assertEquals(tick + 1, GunFireTiming.shotTravelTicks(Math.nextUp(boundary)));
    }
  }
}
