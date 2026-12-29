package dev.portalix.client.portal;

import net.minecraft.world.entity.Entity;

final class PortalHeadRotation {
  private PortalHeadRotation() {}

  static void interpolate(Entity entity, float yaw, int length, float tickSpeed) {
    entity.lerpHeadTo(yaw);
  }
}
