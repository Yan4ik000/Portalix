package dev.portalix.portal;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PortalRoutesTest {
  private static final PortalLink A = link(new UUID(1, 2), 3, 4, 5);
  private static final PortalLink B = link(new UUID(6, 7), 8, 9, 10);

  private static PortalLink link(UUID gun, long generation, long entranceId, long exitId) {
    var entrance = new PortalInstance(
        new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO, new Vec3(0, 0, 1), new Vec3(0, 1, 0), 1, 2),
        0, entranceId, PortalGunVariant.STANDARD);
    var exit = new PortalInstance(
        new PortalEndpoint(TestLevel.DIMENSION, new Vec3(10, 0, 0), new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2),
        0, exitId, PortalGunVariant.STANDARD);
    return new PortalLink(gun, generation, entrance, exit);
  }

  @Test void identityMatchingDoesNotDependOnTheDecodedGeometryRecord() {
    var copy = new PortalLink(A.gun(), A.generation(),
        new PortalInstance(A.entrance().endpoint(), A.entrance().bornTick() + 1,
            A.entrance().identity(), A.entrance().variant()), A.exit());
    assertNotEquals(A, copy);
    assertTrue(PortalRoutes.matches(List.of(A, B), List.of(copy, B)));
    assertEquals(List.of(), PortalRoutes.simplify(List.of(A, copy.inverse())));
    assertEquals(List.of(B), PortalRoutes.afterCrossing(List.of(copy, B), A));
    var fullFrame = Collections.nCopies(PortalViewLimits.CAMERA_DEPTH, A);
    assertTrue(PortalViewLimits.canCross(fullFrame, copy.inverse()));
    assertFalse(PortalViewLimits.canCross(fullFrame, B));
  }

  @Test void onlyAdjacentInverseIdentitiesCancel() {
    var replacement = new PortalLink(A.gun(), A.generation() + 1, A.entrance(), A.exit());
    assertEquals(List.of(A, B, A.inverse()), PortalRoutes.simplify(List.of(A, B, A.inverse())));
    assertEquals(List.of(A, replacement.inverse()), PortalRoutes.simplify(List.of(A, replacement.inverse())));
    assertFalse(PortalRoutes.matches(List.of(A, B), List.of(B, A)));
    assertFalse(PortalRoutes.matches(List.of(A), List.of(A.inverse())));
    assertFalse(PortalRoutes.matches(List.of(A), List.of(replacement)));
  }

  @Test void currentResolutionRejectsClosedAndReplacedGenerations() {
    var replacement = new PortalLink(A.gun(), A.generation() + 1, A.entrance(), A.exit());
    assertSame(A, PortalRoutes.resolve(A, List.of(replacement, A)));
    assertNull(PortalRoutes.resolve(A, List.of(replacement)));
    assertNull(PortalRoutes.resolve(A, List.of(A.inverse())));
    assertNull(PortalRoutes.resolve(A, List.of()));
  }

  @Test void aCanonicalPathOwnsOnlyItsRemainingValues() {
    var input = new ArrayList<>(List.of(A, B, B.inverse()));
    var path = PortalRoutes.simplify(input);
    input.clear();
    assertEquals(List.of(A), path);
    assertThrows(UnsupportedOperationException.class, () -> path.add(B));
    assertEquals(List.of(A.inverse(), B), PortalRoutes.afterCrossing(List.of(A, A.inverse(), B), A));
  }

  @Test void routeReductionCancelsOnlyMatchingAdjacentInverseCrossings() {
    var a = PortalLinkId.fromLink(A);
    var b = PortalLinkId.fromLink(B);
    var replacement = PortalLinkId.fromLink(new PortalLink(A.gun(), A.generation() + 1, A.entrance(), A.exit()));
    assertEquals(List.of(), PortalRoutes.simplifyIds(List.of(a, a.inverse())));
    assertEquals(List.of(a, b, a.inverse()), PortalRoutes.simplifyIds(List.of(a, b, a.inverse())));
    assertEquals(List.of(a, replacement.inverse()), PortalRoutes.simplifyIds(List.of(a, replacement.inverse())));
  }
}
