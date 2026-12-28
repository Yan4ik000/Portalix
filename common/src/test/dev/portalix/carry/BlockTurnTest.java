package dev.portalix.carry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

final class BlockTurnTest {
  @Test void thresholdsFollowTheLastStepInBothDirections() {
    for (int sign : new int[]{1, -1}) {
      var turn = new BlockTurn(17);
      int steps = 0;
      for (int angle : new int[]{49, 50, 41, 40, 50, 139, 140, 131, 130}) {
        steps = turn.advance(17 + sign * angle, steps, step -> true);
        int expected = switch (angle) {
          case 49, 40 -> 0;
          case 140, 131 -> 2;
          default -> 1;
        };
        assertEquals(sign * expected, steps, "angle " + sign * angle);
      }
    }
  }

  @Test void fastTurnsCrossTheYawSeamWithoutReversing() {
    var turn = new BlockTurn(170);
    assertEquals(0, turn.advance(-175, 0, step -> true));
    assertEquals(2, turn.advance(-45, 0, step -> true));
    assertEquals(4, turn.advance(130, 2, step -> true));
    assertEquals(4, turn.advance(179, 4, step -> true));
    assertEquals(4, turn.advance(-179, 4, step -> true));
    assertEquals(2, turn.advance(20, 4, step -> true));
  }

  @Test void portalTurnPreservesAnUnfinishedCameraStep() {
    var turn = new BlockTurn(131);
    assertEquals(0, turn.advance(179, 0, step -> true));
    turn.rebase(-90);
    assertEquals(0, turn.advance(90, 0, step -> true));
    assertEquals(1, turn.advance(91, 0, step -> true));
    turn.rebase(-270);
    assertEquals(1, turn.advance(-179, 1, step -> true));
  }

  @Test void wallDoesNotMoveTheReferenceAngle() {
    var turn = new BlockTurn(0);
    assertEquals(0, turn.advance(52, 0, step -> false));
    assertEquals(0, turn.advance(47, 0, step -> true));
    assertEquals(0, turn.advance(90, 0, step -> false));
    assertEquals(1, turn.advance(90, 0, step -> true));
  }

  @Test void narrowOpeningLimitsTheInitialTurn() {
    double angle = BlockTurn.clearAngle(.5, 1, .51);
    assertEquals(.51, .5 * Math.cos(angle) + Math.sin(angle), 1e-12);
    assertEquals(0, BlockTurn.clearAngle(.5, 1, .5));
    assertEquals(Double.POSITIVE_INFINITY, BlockTurn.clearAngle(.5, 1, 1.2));
  }

  @Test void cornerBlocksOnlyTheArcSweptTowardsIt() {
    var corner = new AABB(.6, 0, -1.6, 1.6, 1, -.6);
    double clockwise = BlockTurn.clearArc(1, .5, corner, true);
    double reverse = BlockTurn.clearArc(1, .5, corner, false);
    assertTrue(clockwise > Math.PI / 2 && clockwise < Math.PI);
    assertTrue(reverse > 0 && reverse < Math.PI / 2);
    assertEquals(clockwise, Math.PI / 2 + BlockTurn.clearArc(.5, 1, corner, true), 1e-12);
    // The reverse arc from the swapped extents retraces the same quarter turn.
    assertTrue(BlockTurn.clearArc(.5, 1, corner, false) > Math.PI / 2);
  }

  @Test void fastTurnChecksTheWholeArc() {
    var turn = new BlockTurn(0);
    assertEquals(0, turn.advance(160, 0, steps -> steps == 1));
    assertEquals(1, turn.advance(90, 0, steps -> steps == 1));
  }

  @Test void visibleCornerReachesPastTheMotionHull() {
    var wall = new AABB(.7, 0, -2, 1.7, 1, 2);
    double angle = BlockTurn.clearArc(.5, .5, wall, true);
    assertEquals(.7, .5 * (Math.cos(angle) + Math.sin(angle)), 1e-12);
    assertEquals(Double.POSITIVE_INFINITY, BlockTurn.clearArc(.5, .5, wall.move(.01, 0, 0), false));
  }
}
