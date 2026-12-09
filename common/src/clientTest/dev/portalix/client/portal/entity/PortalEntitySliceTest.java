package dev.portalix.client.portal.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.portalix.api.PortalInstance;
import dev.portalix.portal.PortalLink;
import dev.portalix.test.ClientPortalFixtures;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PortalEntitySliceTest {
  @Test
  void onlyTheBodyCanProjectAnExitShadow() {
    var entrance = ClientPortalFixtures.endpoint(new Vec3(0, 1, 0), Direction.SOUTH);
    var exit = ClientPortalFixtures.endpoint(new Vec3(16, 1, 0), Direction.NORTH);
    var link = new PortalLink(new UUID(0, 1), 1,
        new PortalInstance(entrance, 0, 1, null), new PortalInstance(exit, 0, 2, null));
    var body = new AABB(-.25, .25, .2, .25, 1.75, .7);
    var model = new AABB(-.25, .25, -.1, .25, 1.75, .7);

    var slices = PortalEntitySlice.split(List.of(), link, model, body.getCenter());
    assertTrue(slices.getFirst().projectsShadow(body));
    assertFalse(slices.getLast().projectsShadow(body));

    var crossingBody = body.move(0, 0, -.3);
    var crossingSlices = PortalEntitySlice.split(List.of(), link, model.move(0, 0, -.3), crossingBody.getCenter());
    assertTrue(crossingSlices.getLast().projectsShadow(crossingBody));
  }
}
