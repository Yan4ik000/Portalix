package dev.portalix.carry;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.carry.CarryMotionPath.Node;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalCollisionWorld;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class CarriedMotionTest {
  private static final Vec3 EXIT = new Vec3(2048, -20, 333);
  private static final AABB HULL = new AABB(-.25, -.9, -.25, .25, .9, .25);

  private static PortalLink wallToFloor() {
    return wallToHorizontal(1, new Vec3(0, 0, 1));
  }

  private static PortalLink wallToHorizontal(int normal, Vec3 up) {
    var front = new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO,
        new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
    var back = new PortalEndpoint(TestLevel.DIMENSION, EXIT,
        new Vec3(0, normal, 0), up, 1, 2);
    return new PortalLink(new UUID(1, 2), 5,
        new PortalInstance(front, 0, 4, PortalGunVariant.STANDARD),
        new PortalInstance(back, 1, 5, PortalGunVariant.STANDARD));
  }

  @Test void pairedBlockUsesTheSameQuarterTurnForClearanceAndReturn() {
    var chest = AABB.ofSize(Vec3.ZERO, CarriedBlock.WIDTH, .875, 1 + CarriedBlock.WIDTH);
    for (int normal : new int[]{-1, 1}) {
      var link = wallToHorizontal(normal, new Vec3(1, 0, 0));
      var step = BlockTurn.portalSteps(link);
      assertEquals(1, Math.abs(step));
      assertEquals(-step, BlockTurn.portalSteps(link.inverse()));
      var sideways = BlockTurn.swapAxes(chest);
      var wall = link.entrance().endpoint();
      assertTrue(PortalAperture.fitHull(wall, sideways, Vec3.ZERO).isEmpty());
      assertTrue(PortalAperture.fitHull(wall, BlockTurn.swapAxes(sideways), Vec3.ZERO).isPresent());
    }
  }

  @Test void orientationSurvivesRoundTripsAtObliquePortalAngles() {
    for (int degrees = 0; degrees < 360; degrees += 5) {
      double angle = Math.toRadians(degrees);
      for (int normal : new int[]{-1, 1}) {
        var link = wallToHorizontal(normal, new Vec3(Math.sin(angle), 0, Math.cos(angle)));
        int forward = BlockTurn.portalSteps(link);
        int back = BlockTurn.portalSteps(link.inverse());
        assertEquals(0, (forward + back) & 3);
      }
    }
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
    }
    assertEquals(new Vec3(0, 4, 0), path.movement());
  }

  @Test void fittingAnOffCenterArrivalMovesThePivotWithoutAddingSidewaysSpeed() {
    var link = wallToFloor().inverse();
    var entrance = EXIT.add(.15, 0, 0);
    var exit = new Vec3(.01, 0, 0);
    var offset = exit.subtract(link.transform().point(entrance));
    var path = CarryMotionPath.ofNodes(List.of(
        new Node(entrance.add(0, 1, 0), null), new Node(entrance, null),
        new Node(exit, link, offset), new Node(exit.add(0, 0, -1), null)));
    assertEquals(0, path.center(.5f).distanceTo(exit), 1e-7);
    assertEquals(0, path.point(entrance).distanceTo(exit), 1e-7);
    assertEquals(new Vec3(0, 0, -2), path.movement());
  }

  @Test void releasingExactlyAtTheSeamKeepsBothAxesInTheExitFrame() {
    var link = wallToFloor();
    var path = CarryMotionPath.ofNodes(List.of(
        new Node(new Vec3(-.25, 0, -1), null), new Node(new Vec3(0, 0, -1), null),
        new Node(Vec3.ZERO, null), new Node(EXIT, link)));
    var expected = link.transform().vector(new Vec3(.25, 0, 1));
    assertEquals(0, path.movement().distanceTo(expected), 1e-12);
  }

  @Test void releaseInheritsTheDiagonalStepAcrossCollisionAxes() {
    var start = EXIT.add(0, .4, 0);
    var body = AABB.ofSize(start, .98, 1, .98);
    var floor = new AABB(-2, -1, -2, 2, 0, 2).move(EXIT);
    var scene = PortalCollisionWorld.material(wallToFloor().inverse(), List.of(floor), List.of());
    for (double dx : new double[]{-.001, 0, .001}) {
      var delta = new Vec3(dx, -.2, 0);
      var path = new CarryMotionPath(scene.path(body, delta));
      assertEquals(0, path.movement().distanceTo(delta), 1e-10);
    }
  }

  @Test void malformedSeamIsRejectedBeforeItCanIntroduceAnInterpolationGap() {
    assertThrows(IllegalArgumentException.class, () -> CarryMotionPath.ofNodes(List.of(
        new Node(Vec3.ZERO, null), new Node(EXIT.add(.1, 0, 0), wallToFloor()))));
  }

  @Test void aDiagonalSlideCanPassACornerButCannotCutThroughIt() {
    var panel = AABB.ofSize(new Vec3(.1, 1, .05), 3.0 / 16, 2, 1);
    var move = new Vec3(.80625, 0, .45);
    var post = new AABB(.375, 0, -.625, .625, 1.5, -.375);
    assertTrue(panel.expandTowards(move).intersects(post));
    assertTrue(CarryCollisionSweep.clear(panel, move, List.of(post)));
    assertFalse(CarryCollisionSweep.clear(panel, move, List.of(post.move(0, 0, .1))));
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
      public CarryCollisionSweep.Result sweep(Vec3 center, Vec3 desired, CarryAnchor.Goal goal) {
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
