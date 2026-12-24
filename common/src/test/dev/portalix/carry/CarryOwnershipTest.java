package dev.portalix.carry;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.portal.PortalLinkId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CarryOwnershipTest {
  private static final UUID OWNER = new UUID(10, 11);
  private static final UUID TARGET = new UUID(20, 21);
  private static final PortalLinkId FIRST = new PortalLinkId(new UUID(1, 2), 5, 4, 5);
  private static final PortalLinkId SECOND = new PortalLinkId(new UUID(3, 4), 9, 9, 8);
  private final CarryBindings bindings = new CarryBindings();

  @Test void snapshotWithoutRouteDoesNotEraseTheExistingPath() {
    var route = new ArrayList<>(List.of(FIRST));
    bindings.bind(1, 2, OWNER, TARGET, route);
    route.clear();
    bindings.bind(1, 2, OWNER, TARGET, null);
    assertEquals(List.of(FIRST), bindings.owner(1).route);
    bindings.bind(1, 2, OWNER, TARGET, List.of());
    assertTrue(bindings.owner(1).route.isEmpty());
  }

  @Test void delayedDetachCannotReleaseTheNextEntityWithTheSameNumericId() {
    bindings.bind(1, 2, OWNER, TARGET, List.of(FIRST));
    var stale = bindings.target(2, TARGET);
    var replacement = new UUID(30, 31);
    bindings.bind(1, 2, OWNER, replacement, List.of(SECOND));
    bindings.unbind(2, TARGET);
    bindings.removeRelation(stale);
    bindings.crossed(2, TARGET, FIRST, false);
    assertNull(bindings.target(2, TARGET));
    assertSame(bindings.owner(1), bindings.target(2, replacement));
    assertEquals(List.of(SECOND), bindings.owner(1).route);
  }

  @Test void ownerAndTargetCrossingsCancelInEitherArrivalOrder() {
    for (boolean targetFirst : new boolean[] {true, false}) {
      bindings.bind(1, 2, OWNER, TARGET, List.of());
      if (targetFirst) {
        bindings.crossed(2, TARGET, FIRST, false);
        assertEquals(List.of(FIRST), bindings.owner(1).route);
        bindings.crossed(1, OWNER, FIRST, true);
      } else {
        bindings.crossed(1, OWNER, FIRST, true);
        assertEquals(List.of(FIRST.inverse()), bindings.owner(1).route);
        bindings.crossed(2, TARGET, FIRST, false);
      }
      assertTrue(bindings.owner(1).route.isEmpty());
    }
  }

  @Test void movingTheHolderUpdatesTheNearEndOnly() {
    bindings.bind(1, 2, OWNER, TARGET, List.of(FIRST));
    bindings.crossed(2, TARGET, SECOND, false);
    bindings.crossed(1, OWNER, FIRST, true);
    assertEquals(List.of(SECOND), bindings.owner(1).route);
    var newGeneration = new PortalLinkId(SECOND.gun(), 10, SECOND.entrance(), SECOND.exit());
    bindings.crossed(1, OWNER, newGeneration, true);
    assertEquals(List.of(newGeneration.inverse(), SECOND), bindings.owner(1).route);
  }

  @Test void retargetingRemovesBothOldDirectionsButLeavesOtherOwnersAlone() {
    bindings.bind(1, 2, OWNER, TARGET, null);
    var other = new UUID(30, 31);
    var third = new UUID(40, 41);
    bindings.bind(3, 4, other, third, null);
    bindings.bind(5, 6, new UUID(50, 51), new UUID(60, 61), null);
    bindings.bind(1, 4, OWNER, third, null);
    assertNull(bindings.owner(3));
    assertNull(bindings.target(2, TARGET));
    assertSame(bindings.owner(1), bindings.target(4, third));
    assertEquals(6, bindings.owner(5).targetId);
  }
}
