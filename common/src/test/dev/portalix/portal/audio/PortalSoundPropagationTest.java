package dev.portalix.portal.audio;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import java.util.List;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class PortalSoundPropagationTest {
  private static final DoubleUnaryOperator GAIN = distance -> 1 / (1 + distance);
  private static final PortalSoundPropagation.Transmission CLEAR = (a, b, radius) -> 1;
  private static final Vec3 LISTENER = new Vec3(0, 1, -3);
  private static final Vec3 DISC = new Vec3(400, 1, -2);
  private static final PortalLink LINK = new PortalLink(new UUID(1, 2), 4, wall(0, 0), wall(400, 1));
  private final PortalSoundPropagation.Routes routes = PortalSoundPropagation.prepare(List.of(LINK, LINK.inverse()));

  private static PortalInstance wall(int x, int index) {
    var endpoint = new PortalEndpoint(TestLevel.DIMENSION, new Vec3(x, 1, 0),
        new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
    return new PortalInstance(endpoint, index, index + 1, PortalGunVariant.STANDARD);
  }

  @Test void centeredSoundHasTheSameDelayAndAttenuationInEitherDirection() {
    assertEquals(2, routes.size());
    var path = routes.findPath(LISTENER, DISC, GAIN, 0, CLEAR);
    var back = routes.findPath(DISC, LISTENER, GAIN, 0, CLEAR);
    assertEquals(List.of(LINK), path.links());
    assertEquals(List.of(LINK.inverse()), back.links());
    assertEquals(5, path.distance(), 1e-8);
    assertEquals(path.distance(), back.distance(), 1e-8);
    assertEquals(1.0 / 6, path.gain(), 1e-8);
    assertEquals(0, path.position().distanceTo(new Vec3(0, 1, 2)), 1e-8);
    assertEquals(25, routes.delayDistanceSquared(LISTENER, DISC), 1e-8);
    assertTrue(routes.withinDistance(LISTENER, DISC, 5));
    assertFalse(routes.closerThan(LISTENER, DISC, 5));
  }

  @Test void aNearbyDiscAndASourceBehindTheWallUseOnlyDirectSound() {
    for (var source : List.of(LISTENER.add(1, 0, 0), DISC.add(0, 0, 4))) {
      var path = routes.findPath(LISTENER, source, GAIN, 0, CLEAR);
      assertTrue(path.links().isEmpty());
      assertEquals(source, path.position());
      assertEquals(GAIN.applyAsDouble(LISTENER.distanceTo(source)), path.gain(), 1e-9);
    }
  }

  @Test void bothSegmentsAttenuateAnOffAxisSourceAndOcclusionIsReevaluated() {
    var source = DISC.add(4, 0, 0);
    PortalSoundPropagation.Transmission partial = (a, b, radius) -> .5;
    var search = routes.beginSearch(LISTENER, source, GAIN, .25, partial);
    search.screen();
    var path = search.resolve(partial);
    assertEquals(List.of(LINK), path.links());
    assertTrue(path.distance() > Math.hypot(4, 5));
    assertEquals(.25, path.transmission(), 1e-9);
    assertEquals(path, routes.findPath(LISTENER, source, GAIN, .25, partial));
    // A blocked exit changes the winning path even if the direct gain and geometry stayed fixed.
    PortalSoundPropagation.Transmission blocked = (a, b, radius) -> a.x > 390 ? 0 : .5;
    assertTrue(search.restart(LISTENER, source, blocked));
    assertTrue(search.resolve(blocked).links().isEmpty());
    assertFalse(search.restart(LISTENER.add(1, 0, 0), source, partial));
    assertEquals(List.of(LINK), search.resolve(partial).links());
  }
}
