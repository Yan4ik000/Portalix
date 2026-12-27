package dev.portalix.portal;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.portal.query.PlayerPortalVisibility.Observer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PlayerPortalVisibilityTest {
  @Test void horizontalAndVerticalTrackingLimitsMustMatchTheSameEye() {
    var player = new PlayerPortalVisibility();
    var near = new Vec3(3, 160, 4);
    var far = new Vec3(128, 64, 0);
    player.observe(new LongOpenHashSet(), List.of(observer(near), observer(far)), new LongOpenHashSet());

    assertTrue(player.eyeWithinRange(new Vec3(0, 192, 0), 25, 32 * 32));
    assertFalse(player.eyeWithinRange(new Vec3(0, 64, 0), 25, 32 * 32));
    assertTrue(player.eyeWithinHorizontalRange(new Vec3(0, 64, 0), 25));
  }

  private static Observer observer(Vec3 eye) {
    var exit = new PortalEndpoint(TestLevel.DIMENSION, eye, new Vec3(0, 0, 1), new Vec3(0, 1, 0), 1, 2);
    return new Observer(eye, exit, false, 4);
  }

  @Test void serverDelaysLoadingExactlyThirtyTicksAndRampsOnlyToTheClientLimit() {
    var player = new PlayerPortalVisibility();
    for (int preview : new int[] {4, 8, 12}) {
      player.portalCrossed(1000, preview);
      assertEquals(1030, player.resumeLoadingAt());
      assertEquals(preview, player.loadingRadius(1000, 12, 12));
      assertTrue(player.delayingLoading(1029));
      assertFalse(player.delayingLoading(1030));
      int previous = preview;
      for (int i = 0; i <= 60; i++) {
        int current = player.trackingDistance(1000 + i, 12);
        if (i <= 30) assertEquals(preview, current);
        assertTrue(current >= previous && current <= Math.min(12, previous + 1));
        previous = current;
      }
      assertEquals(12, previous);
      assertFalse(player.loadingTransitionActive(1060));
    }
  }

  @Test void reversingAtAPartialRadiusRestartsTheHoldFromThatRadius() {
    var player = new PlayerPortalVisibility();
    player.portalCrossed(165, 4);
    int current = player.trackingDistance(208, 12);
    assertTrue(current > 4 && current < 12);
    player.portalCrossed(208, current);
    for (int tick = 208; tick <= 238; tick++) assertEquals(current, player.trackingDistance(tick, 12));
    assertEquals(12, player.trackingDistance(270, 12));
    player.resumeLoading();
    assertEquals(0, player.resumeLoadingAt());
    assertEquals(12, player.trackingDistance(209, 12));
  }

  @Test void changingServerCapWhileHoldingArrivalNeverExceedsThatCap() {
    var player = new PlayerPortalVisibility();
    player.portalCrossed(300, 14);
    assertEquals(6, player.loadingRadius(303, 18, 6));
    assertEquals(5, player.loadingRadius(304, 5, 18));
    assertEquals(14, player.arrivalRadius());
    assertEquals(14, player.loadingRadius(305, 18, 18));
  }
}
