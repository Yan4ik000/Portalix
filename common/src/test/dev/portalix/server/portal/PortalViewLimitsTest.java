package dev.portalix.server.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalViewLimits;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PortalViewLimitsTest {
  private static final PortalLink FIRST = link(0, 400);
  private static final PortalLink SECOND = link(416, 800);

  @BeforeAll static void bootstrap() {
    // ChunkPos initializes game registries on some Minecraft versions.
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  @Test void previewRespectsOwnershipEvenWhenBothRequestedRadiiAreEqual() {
    var limits = new PortalViewLimits(12, 6, 1);
    assertEquals(12, limits.ownPreview(16, 16));
    assertEquals(6, limits.otherPreview(16, 16));
    assertEquals(4, limits.otherPreview(16, 4));
    assertEquals(5, limits.ownPreview(5, 16));
  }

  @Test void disablingNestedViewsAlsoStopsSpeculativeLoading() {
    var direct = plan(0, true, false);
    assertEquals(1, direct.centers().size());
    assertEquals(1, direct.simulationCenters().size());
    assertEquals(2, plan(1, true, false).centers().size());
  }

  @Test void clientRequestsCannotExceedTheServerDepth() {
    var direct = plan(0, false, true);
    assertEquals(1, direct.observers().size());
    assertEquals(FIRST.exit().endpoint(), direct.observers().getFirst().exit());
    assertEquals(2, plan(1, false, true).observers().size());
  }

  private static PortalObservationPlanner.Geometry plan(int depth, boolean prefetch, boolean request) {
    var first = PortalLinkId.fromLink(FIRST);
    var second = PortalLinkId.fromLink(SECOND);
    var links = Map.of(first, FIRST, second, SECOND);
    var limits = new PortalViewLimits(12, 6, depth);
    var camera = new PortalObservationPlanner.Viewpoint(Vec3.ZERO, Vec3.ZERO, List.of(), 0);
    return PortalObservationPlanner.plan(Vec3.ZERO, Vec3.ZERO, 8, link -> limits.maxOtherRadius(),
        (point, distance) -> prefetch ? List.of(FIRST, SECOND) : List.of(), camera,
        request ? List.of(List.of(first), List.of(first, second)) : List.of(), limits.maxViewPath(), links::get);
  }

  private static PortalLink link(int start, int end) {
    return new PortalLink(new UUID(start, end), 1, wall(start, 0), wall(end, 1));
  }

  private static PortalInstance wall(int x, int index) {
    var endpoint = new PortalEndpoint(TestLevel.DIMENSION, new Vec3(x, 1, 0),
        new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
    return new PortalInstance(endpoint, index, x + 1, PortalGunVariant.STANDARD);
  }
}
