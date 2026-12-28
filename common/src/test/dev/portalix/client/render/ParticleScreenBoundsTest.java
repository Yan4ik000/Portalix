package dev.portalix.client.render;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.client.portal.render.PortalScreenRegion;
import org.junit.jupiter.api.Test;

class ParticleScreenBoundsTest {
  @Test void particleCopyKeepsFilteringNeighboursInsideTheScissor() {
    var bounds = new ParticleScreenBounds(-.25F, -.25F, .25F, .25F);
    // The projected edges fall halfway through pixels on both axes.
    assertEquals(new PortalScreenRegion(36, 21, 28, 18), bounds.area(100, 60, null));
    var scissor = new PortalScreenRegion(50, 10, 30, 20);
    assertEquals(new PortalScreenRegion(50, 21, 14, 9), bounds.area(100, 60, scissor));
    assertNull(bounds.area(100, 60, new PortalScreenRegion(64, 10, 16, 20)));
  }

  @Test void fullScreenFallbackStillRespectsTheViewport() {
    var bounds = ParticleScreenBounds.FULL_SCREEN;
    assertEquals(PortalScreenRegion.full(100, 60), bounds.area(100, 60, null));
    var scissor = new PortalScreenRegion(12, 30, 50, 20);
    assertEquals(scissor, bounds.area(100, 60, scissor));
  }
}
