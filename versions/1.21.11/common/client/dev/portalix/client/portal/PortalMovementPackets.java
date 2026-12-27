package dev.portalix.client.portal;

import dev.portalix.client.ClientNetworking;
import dev.portalix.network.portal.EntityPortalCrossingPayload;
import dev.portalix.network.portal.PortalPositionCorrectionPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;

final class PortalMovementPackets {
  private PortalMovementPackets() {}

  static void registerEntityCorrection(ClientNetworking.Registration registration) {}

  static PortalPositionCorrectionPayload ownerCorrection(EntityPortalCrossingPayload packet) {
    return new PortalPositionCorrectionPayload(packet.resumeLoadingAt(), 0);
  }

  static void setPosition(Entity entity, Vec3 position) {
    entity.setPos(position);
  }

  static void resetMinecartInterpolation(Entity entity) {
    if (entity instanceof AbstractMinecart minecart
        && minecart.getBehavior() instanceof RemotePortalInterpolation.MinecartAccess access)
      access.portalix$resetInterpolation();
  }

  static Vec3 previousPosition(Entity entity) {
    return entity.oldPosition();
  }

  static void restorePreviousPose(Entity entity, Vec3 previous, float oldYaw, float oldPitch) {
    entity.setOldPosAndRot(previous, oldYaw, oldPitch);
  }
}
