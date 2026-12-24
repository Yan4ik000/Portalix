package dev.portalix.portal.placement;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class SurfacePlacementTest {
  private static PortalEndpoint wall(double x, double y) {
    return new PortalEndpoint(TestLevel.DIMENSION, new Vec3(x, y, 5), new Vec3(0, 0, -1),
        new Vec3(0, 1, 0), 1, 2);
  }

  @Test void wallBumpMovesToTheNearestFreeSideWithoutMovingTheOriginal() {
    var original = wall(.5, 1);
    for (double dx : new double[] {-.49, -.3, -.08, 0, .08, .3, .49}) {
      var result = PortalPlacementSolver.findPlacement(wall(.5 + dx, 1), List.of(original), p -> true)
          .orElseThrow();
      assertFalse(PortalSurface.overlapsPortal(result, original));
      assertEquals(1 + 1.0 / 64, Math.abs(result.center().x - .5), 1e-6);
      if (dx != 0) assertEquals(Math.signum(dx), Math.signum(result.center().x - .5));
      assertEquals(1, result.center().y);
      assertEquals(5, result.center().z);
    }
  }

  @Test void negativeCoordinatesAtCellBoundariesHaveExactlyTwoSupports() {
    for (int x : new int[] {-29_999_991, -17, -16, -1, 0, 15, 16, 29_999_991}) {
      var cells = Set.of(new BlockPos(x, -10, 5), new BlockPos(x, -9, 5));
      var result = PortalPlacementSolver.findPlacement(wall(x + .5, -9), List.of(), cells::contains)
          .orElseThrow();
      assertEquals(cells, Set.copyOf(PortalSurface.placementFootprint(result).blocks()));
    }
  }

  @Test void unsupportedCenterAndSingleBlockCannotCreateAFreeFloatingPortal() {
    var center = wall(.5, 1);
    assertTrue(PortalPlacementSolver.findPlacement(center, List.of(), p -> false).isEmpty());
    assertTrue(PortalPlacementSolver.findPlacement(center, List.of(),
        p -> p.equals(new BlockPos(0, 1, 5))).isEmpty());
  }

  @Test void bumpAtAnObstacleAndAtTheEndOfAWallRespectsTheEntireFootprint() {
    var original = wall(24.5, 82.5);
    for (var point : new double[] {25.77, 20.12}) {
      var candidate = PortalPlacementSolver.findPlacement(wall(point, 82.5), List.of(original),
          p -> p.getX() >= 20 && p.getX() <= 28 && p.getX() != 26).orElseThrow();
      assertEquals(point > 24 ? 25.5 : 20.5, candidate.center().x, 1e-6);
      assertFalse(PortalSurface.overlapsPortal(candidate, original));
    }
  }

  @Test void floorStaysWithinTheSupportWhenAimingAlongADiagonal() {
    var center = new Vec3(.5, 20, 1);
    var diagonal = new PortalEndpoint(TestLevel.DIMENSION, center, new Vec3(0, 1, 0),
        new Vec3(.6, 0, .8), 1, 2);
    var cells = Set.of(new BlockPos(0, 19, 0), new BlockPos(0, 19, 1));
    var placed = PortalPlacementSolver.findPlacement(diagonal, List.of(), cells::contains).orElseThrow();
    assertEquals(cells, Set.copyOf(PortalSurface.placementFootprint(placed).blocks()));
    assertEquals(1, Math.abs(placed.up().z), 1e-8);
  }
}
