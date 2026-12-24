package dev.portalix.carry;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.carry.CarryMotionPath.Node;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class CarriedMotionTest {
  private static final Vec3 EXIT = new Vec3(2048, -20, 333);
  private static final AABB HULL = new AABB(-.25, -.9, -.25, .25, .9, .25);

  private static PortalLink wallToFloor() {
    var front = new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO,
        new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
    var back = new PortalEndpoint(TestLevel.DIMENSION, EXIT,
        new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1, 2);
    return new PortalLink(new UUID(1, 2), 5,
        new PortalInstance(front, 0, 4, PortalGunVariant.STANDARD),
        new PortalInstance(back, 1, 5, PortalGunVariant.STANDARD));
  }

  @Test void interpolationTraversesDistantSeamWithoutFlyingAcrossTheMap() {
    var link = wallToFloor();
    var path = CarryMotionPath.ofNodes(List.of(
        new Node(new Vec3(0, 0, -2), null), new Node(Vec3.ZERO, null),
        new Node(EXIT, link), new Node(EXIT.add(0, 2, 0), null)));
    for (int i = 0; i <= 64; i++) {
      float t = i / 64f;
      Vec3 point = t < .5 ? new Vec3(0, 0, 4 * t - 2) : EXIT.add(0, 4 * t - 2, 0);
      assertEquals(point, path.center(t));
      assertEquals(t < .5 ? List.of() : List.of(link), path.crossings(t));
      assertEquals(4, path.movement(t).length(), 1e-7);
    }
    assertEquals(new Vec3(0, 4, 0), path.movement(1));
  }

  @Test void malformedSeamIsRejectedBeforeItCanIntroduceAnInterpolationGap() {
    assertThrows(IllegalArgumentException.class, () -> CarryMotionPath.ofNodes(List.of(
        new Node(Vec3.ZERO, null), new Node(EXIT.add(.1, 0, 0), wallToFloor()))));
  }

  @Test void slidingAlongAThinWallPreservesTangentialMotion() {
    var wall = new AABB(1, -2, -10, 1.01, 2, 10);
    var displacement = new Vec3(32, .4, 3);
    var result = CarryCollisionSweep.move(HULL, displacement, List.of(wall));
    var end = result.path().end();
    assertEquals(.75, end.x, 1e-6);
    assertEquals(.4, end.y, 1e-6);
    assertEquals(3, end.z, 1e-6);
    assertFalse(wall.intersects(HULL.move(end)));
    assertEquals(new Vec3(0, .4, 3), result.constrain(displacement));
  }

  @Test void approachingAndLeavingAWallDoesNotSnapToTheAdjustedAim() {
    var wall = new AABB(1, -2, -10, 2, 2, 10);
    var world = new CarryCollisionWorld() {
      public AABB bounds() { return HULL; }
      public List<AABB> obstacles(AABB query, int maxShapes, int maxBoxes) { return List.of(wall); }
      public CarryCollisionSweep.Result sweep(Vec3 center, Vec3 desired) {
        return CarryCollisionSweep.move(HULL.move(center), desired.subtract(center), List.of(wall));
      }
    };
    var motion = new CarryFollowMotion(Vec3.ZERO);
    var start = new Vec3(.6, 0, 0);
    var aim = new Vec3(1, 0, 0);
    var clear = new CarryAnchor.Goal(start, start, null);
    var blocked = new CarryAnchor.Goal(aim, aim, null);
    var point = motion.step(world, start, clear, .01).end();
    point = motion.step(world, point, blocked, .01).end();
    assertTrue(point.x > start.x && point.x < .68);
    for (int i = 0; i < 20; i++) point = motion.step(world, point, blocked, .01).end();
    assertEquals(.75 - CarryAnchor.SWEEP_MARGIN, point.x, 1e-7);
    var returning = motion.step(world, point, clear, .01).end();
    assertTrue(returning.x < point.x && returning.x > .68);
  }

  @Test void diagonalImpactWithACornerIsIndependentOfObstacleOrder() {
    var xWall = new AABB(1, -3, -2, 1.1, 3, 2);
    var zWall = new AABB(-2, -3, 1, 2, 3, 1.1);
    for (var obstacles : List.of(List.of(xWall, zWall), List.of(zWall, xWall))) {
      var displacement = new Vec3(4, 1, 4);
      var result = CarryCollisionSweep.move(HULL, displacement, obstacles);
      assertEquals(.75, result.path().end().x, 1e-6);
      assertEquals(.75, result.path().end().z, 1e-6);
      assertEquals(1, result.path().end().y, 1e-6);
      assertEquals(new Vec3(0, 1, 0), result.constrain(displacement));
    }
  }
}
