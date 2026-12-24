package dev.portalix.portal.traversal;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class CrossingSequenceTest {
  private static final Vec3 ENTRY = new Vec3(.5, 81, 1);
  private static final Vec3 EXIT = new Vec3(12.5, 81, -5);
  private static final PortalLink LINK = new PortalLink(new UUID(7, 8), 3,
      side(ENTRY, 0, -1), side(EXIT, 1, 1));
  private final EntityPortalState state = new EntityPortalState();

  @Test void overlappingUpdatesOnlyPublishNewEventsOnce() {
    state.initializeCrossingSequence(8);
    var nine = crossing(9);
    var ten = crossing(10);
    var eleven = crossing(11);
    assertEquals(List.of(nine), state.acceptAuthoritative(List.of(crossing(8), nine)));
    assertEquals(List.of(ten, eleven), state.acceptAuthoritative(List.of(nine, ten, eleven)));
    assertTrue(state.acceptAuthoritative(List.of(ten, eleven)).isEmpty());
    assertTrue(state.acceptAuthoritative(List.of(nine)).isEmpty());
    assertFalse(state.acceptAuthoritative(11));
    assertTrue(state.acceptAuthoritative(12));
  }

  @Test void staleSnapshotsCannotAdvanceEitherWatermark() {
    assertTrue(state.acceptSnapshot(100, 5));
    assertFalse(state.acceptSnapshot(100, 6));
    assertFalse(state.acceptSnapshot(99, 9));
    assertTrue(state.acceptSnapshot(101, 5));
    assertTrue(state.acceptAuthoritative(7));
    assertFalse(state.acceptSnapshot(105, 6));
    assertTrue(state.acceptSnapshot(102, 7));
    assertTrue(state.acceptSnapshot(103, 8));
    assertFalse(state.acceptAuthoritative(8));
  }

  @Test void partialAcknowledgmentKeepsLaterPredictionsUntilRollback() {
    state.initializeCrossingSequence(20);
    var first = crossing(21);
    var second = crossing(22);
    state.predict(first);
    state.crossed(first);
    state.predict(second);
    state.crossed(second);
    assertTrue(state.acceptAuthoritative(first.eventId()));
    state.acknowledgePredictionsThrough(first.eventId());
    assertEquals(List.of(second), state.predictions());
    assertSame(second, state.lastCrossing());
    assertEquals(22, state.crossingSequence());

    state.resetPredictionsToAuthority();
    assertFalse(state.hasPredictions());
    assertNull(state.lastCrossing());
    assertEquals(21, state.crossingSequence());
    assertTrue(state.acceptAuthoritative(second.eventId()));
    state.crossed(second);
    state.resetPredictionsToAuthority();
    assertSame(second, state.lastCrossing());
  }

  @Test void changingWorldAllowsAnOlderServerTickAndNewSequence() {
    state.acceptSnapshot(8000, 40);
    state.predict(crossing(41));
    state.crossed(crossing(41));
    state.resetForWorld();
    assertNull(state.lastCrossing());
    assertFalse(state.hasPredictions());
    assertEquals(0, state.crossingSequence());
    assertTrue(state.acceptSnapshot(1, 0));
    assertTrue(state.acceptAuthoritative(1));
  }

  private static PortalInstance side(Vec3 center, int index, int normal) {
    return new PortalInstance(new PortalEndpoint(TestLevel.DIMENSION, center,
        new Vec3(0, 0, normal), new Vec3(0, 1, 0), 1, 2), index, index + 1, PortalGunVariant.STANDARD);
  }

  private static Crossing crossing(long id) {
    var before = ENTRY.add(0, -1, 0);
    return new Crossing(id, LINK, before, EXIT.add(0, -1, 0), new Vec3(0, 0, .4), 0, 0,
        .5, before.add(0, 0, -.2), 1.62f, 0, 0, 1);
  }
}
