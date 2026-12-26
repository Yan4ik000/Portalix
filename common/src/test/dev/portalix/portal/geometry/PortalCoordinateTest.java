package dev.portalix.portal.geometry;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class PortalCoordinateTest {
  private static final Vec3 X = new Vec3(1, 0, 0);
  private static final Vec3 Y = new Vec3(0, 1, 0);
  private static final Vec3 Z = new Vec3(0, 0, 1);

  private static PortalEndpoint opening(Vec3 center, Vec3 n, Vec3 up) {
    return new PortalEndpoint(TestLevel.DIMENSION, center, n, up, 1, 2);
  }

  @Test void invalidFramesCannotPoisonTheTransform() {
    assertThrows(IllegalArgumentException.class, () -> opening(Vec3.ZERO, Vec3.ZERO, X));
    assertThrows(IllegalArgumentException.class, () -> opening(Vec3.ZERO, X, X.scale(-2)));
    assertThrows(IllegalArgumentException.class, () -> opening(new Vec3(0, Double.NaN, 0), X, Y));
    var portal = opening(Vec3.ZERO, X.scale(1e200), new Vec3(1, 2, 0));
    near(X, portal.normal(), 1e-14);
    near(Y, portal.up(), 1e-14);
  }

  @Test void signedAxesMapToTheOppositeFaceWithoutMirroring() {
    var entrance = opening(new Vec3(-3, 5, 8), Z, Y);
    var exit = opening(new Vec3(6, -9, 14), Y, X);
    var transform = new PortalTransform(entrance, exit);
    near(exit.center(), transform.point(entrance.center()), 0);
    near(X, transform.vector(Y), 0);
    near(Y, transform.vector(Z.scale(-1)), 0);
    near(Z.scale(-1), transform.vector(X), 0);
    near(new Vec3(7, -6, 12), transform.point(new Vec3(-1, 6, 5)), 0);
  }

  @Test void randomizedDirectionsAndBoxesRemainConsistentAtTheWorldBorder() {
    long seed = Long.getLong("portalix.seed", 0x64F01C5E);
    var random = new Random(seed);
    for (int index = 0; index < 512; index++) {
      var first = opening(new Vec3(29_999_800, 43, -30), randomVector(random), randomVector(random));
      var second = opening(new Vec3(-12, 127, -29_999_800), randomVector(random), randomVector(random));
      var transform = new PortalTransform(first, second);
      var v = randomVector(random);
      var p = first.center().add(v.scale(8));
      var context = "seed " + seed + ", case " + index;
      assertEquals(0, transform.inversePoint(transform.point(p)).distanceTo(p), 2e-8, context);
      assertEquals(v.length(), transform.vector(v).length(), 1e-12, context);
      var rotated = transform.rotation().transform(new Vector3f((float) v.x, (float) v.y, (float) v.z));
      assertEquals(0, transform.vector(v).distanceTo(new Vec3(rotated.x, rotated.y, rotated.z)), 1e-6, context);

      var box = new AABB(p, p.add(.75, 1.8, .65));
      var bounds = transform.bounds(box);
      var min = new double[] {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
      var max = new double[] {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
      for (int corner = 0; corner < 8; corner++) {
        var point = transform.point(new Vec3(
            (corner & 1) != 0 ? box.maxX : box.minX,
            (corner & 2) != 0 ? box.maxY : box.minY,
            (corner & 4) != 0 ? box.maxZ : box.minZ));
        double[] xyz = {point.x, point.y, point.z};
        for (int axis = 0; axis < 3; axis++) {
          min[axis] = Math.min(min[axis], xyz[axis]);
          max[axis] = Math.max(max[axis], xyz[axis]);
        }
      }
      assertArrayEquals(min, new double[] {bounds.minX, bounds.minY, bounds.minZ}, 2e-8, context);
      assertArrayEquals(max, new double[] {bounds.maxX, bounds.maxY, bounds.maxZ}, 2e-8, context);
    }
  }

  @Test void aReplicaStaysOnTheFrontSideWhileMovementToleratesRoundingAtThePlane() {
    var entry = new PortalInstance(opening(Vec3.ZERO, Z, Y), 0, 1, PortalGunVariant.STANDARD);
    var exit = new PortalInstance(opening(Z.scale(2), Z.scale(-1), Y), 0, 2, PortalGunVariant.STANDARD);
    var link = new PortalLink(new UUID(0, 1), 1, entry, exit);
    var links = List.of(link.inverse(), link);
    var body = AABB.ofSize(Vec3.ZERO, .5, 1, .5);
    var model = body.expandTowards(0, 0, 2);
    var behind = Z.scale(-PortalAperture.PLANE_EPSILON / 2);
    assertNull(PortalAperture.selectIntersectingPortal(links, body, body, behind, null));
    assertSame(link, PortalAperture.selectMovementPortal(links, body, Vec3.ZERO, behind, null, l -> true));
    assertSame(link, PortalAperture.selectIntersectingPortal(links, body, model, Vec3.ZERO, link.inverse()));
    var extended = body.expandTowards(0, 0, 1);
    assertSame(link, PortalAperture.selectIntersectingPortal(links, body.move(Z), extended, Z, null));
  }

  @Test void crossingRequiresEntryIntoThePassableRegion() {
    var wall = opening(Vec3.ZERO, Z, Y);
    var motion = new Vec3(.4, 0, -2);
    var hit = PortalAperture.crossing(wall, new Vec3(0, .9, .5), motion).orElseThrow();
    assertEquals(.25, hit.fraction(), 1e-12);
    near(new Vec3(.1, .9, 0), hit.point(), 1e-12);
    near(new Vec3(.3, 0, -1.5), hit.remaining(), 1e-12);
    assertTrue(PortalAperture.crossing(wall, Z, Z).isEmpty());
    assertTrue(PortalAperture.crossing(wall, Z, X).isEmpty());
    assertTrue(PortalAperture.crossing(wall, new Vec3(.401, 0, .5), motion).isEmpty());
    assertFalse(PortalAperture.containsPassage(opening(Vec3.ZERO, Y, Z), new Vec3(.38, 0, .7)));
    assertTrue(PortalAperture.containsPassage(opening(Vec3.ZERO, Y, Z), new Vec3(.17, 0, .3)));
  }

  @Test void projectedPivotStaysInsideTiltedHorizontalOpeningsAtTheWorldBorder() {
    for (double coordinate : new double[]{31.5, 18_000_000.5, -29_999_800.5}) {
      var center = new Vec3(coordinate, 80, coordinate);
      for (int angle = 0; angle < 360; angle += 5) {
        var up = new Vec3(Math.sin(Math.toRadians(angle)), 0, Math.cos(Math.toRadians(angle)));
        var floor = opening(center, Y, up);
        var ceiling = opening(center, Y.scale(-1), up);
        var outside = center.add(ceiling.right()).add(ceiling.up().scale(1.3));
        var confined = PortalAperture.confine(ceiling, outside);
        var hull = AABB.ofSize(confined, .98, 1, .98);
        assertTrue(PortalAperture.containsPassage(ceiling, hull.getCenter()));
        var projected = PortalAperture.fitHull(floor, hull, outside).orElseThrow();
        assertTrue(PortalAperture.containsPassage(floor, projected));
      }
    }
  }

  @Test void sweptBodyDoesNotTunnelThroughThinObstaclesOrStickWhenMovingAway() {
    for (double x : new double[] {0, -5.125, 29_999_900}) {
      var obstacle = ConvexPolyhedron.box(new AABB(x + 1, -2, -2, x + 1.03125, 2, 2));
      var body = new AABB(x - .5, -.5, -.5, x + .5, .5, .5);
      var hit = obstacle.sweepBox(body, X.scale(40)).orElseThrow();
      assertEquals(.5 / 40, hit.fraction(), 1e-12);
      assertFalse(hit.startedInside());
      near(X.scale(-1), hit.normal(), 1e-12);
      assertTrue(obstacle.sweepBox(body.move(.5, 0, 0), X.scale(-1)).isEmpty());
      assertTrue(obstacle.sweepBox(body.move(0, 3, 0), X.scale(40)).isEmpty());
      assertTrue(obstacle.sweepBox(body.move(.51, 0, 0), X).orElseThrow().startedInside());
    }
  }

  private static Vec3 randomVector(Random random) {
    return new Vec3(random.nextDouble(-1, 1), random.nextDouble(-1, 1), random.nextDouble(-1, 1));
  }

  private static void near(Vec3 expected, Vec3 actual, double tolerance) {
    assertEquals(0, expected.distanceTo(actual), tolerance, () -> "expected " + expected + ", got " + actual);
  }
}
