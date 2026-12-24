package dev.portalix.client.carry.prediction;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.geometry.PortalTransform;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class CarryPlaybackTest {
  private static final Vec3 STEP = new Vec3(.2, 0, 0);

  @Test void observersSeeContinuousTravelWhenUpdatesArriveInPairs() {
    var near = new CarryPlayback(0, Vec3.ZERO, STEP, false, 0, Vec3.ZERO);
    var far = new CarryPlayback(0, Vec3.ZERO, STEP, false, 10, Vec3.ZERO);
    double previous = 0;
    for (int frame = 1; frame <= 360; frame++) {
      double time = frame / 6.0;
      if (frame % 12 == 0) {
        int tick = frame / 6;
        for (int i = tick - 1; i <= tick; i++) {
          near.receive(i, STEP.scale(i), STEP, time);
          far.receive(i, STEP.scale(i), STEP, time + 10);
        }
      }
      double x = near.sample(time).x;
      assertEquals(x, far.sample(time + 10).x, 1e-8);
      if (time > 2) assertTrue(x > previous && x - previous < .05);
      previous = x;
    }
    assertTrue(previous > 11.3);
  }

  @Test void unevenDeliveryOfTheHoldersInputDoesNotStopTheObserverEveryOtherTick() {
    var track = new CarryPlayback(0, Vec3.ZERO, STEP, false, 0, Vec3.ZERO);
    double previous = 0;
    for (int i = 1; i < 24; i++) {
      track.receive(i, STEP.scale(i - i % 2), STEP, i);
      double position = track.sample(i).x;
      if (i > 3) assertEquals(.2, position - previous, 1e-8);
      previous = position;
    }
  }

  @Test void crossingTransformsPendingMotionAsWellAsTheDisplayedPosition() {
    var link = new PortalTransform(
        new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO, new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1, 2),
        new PortalEndpoint(TestLevel.DIMENSION, new Vec3(300, 10, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1, 2));
    var track = new CarryPlayback(0, STEP.scale(-2), STEP, false, 0, STEP.scale(-2));
    track.receive(1, STEP.scale(-1), STEP, 1);
    track.receive(2, Vec3.ZERO, STEP, 2);
    track.transform(link);
    for (int i = 3; i <= 6; i++) {
      track.receive(i, link.point(STEP.scale(i - 2)), link.vector(STEP), i);
      assertEquals(0, link.point(STEP.scale(i - 4.5)).distanceTo(track.sample(i)), 1e-8);
    }
  }

  @Test void flightDoesNotRestartOnLateOrDuplicatePackets() {
    var track = new CarryPlayback(10, Vec3.ZERO, STEP, true, 0, Vec3.ZERO);
    var before = track.sample(1.5);
    track.receive(11, STEP, STEP, 1.5);
    track.receive(11, Vec3.ZERO, Vec3.ZERO, 1.5);
    assertEquals(before, track.sample(1.5));
    assertTrue(track.sample(2).x > before.x);
    assertEquals(track.sample(5), track.sample(50));
  }
}
