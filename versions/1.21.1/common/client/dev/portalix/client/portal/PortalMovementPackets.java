package dev.portalix.client.portal;

import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.network.portal.EntityPortalCrossingPayload;
import dev.portalix.network.portal.PortalEntityCorrectionPayload;
import dev.portalix.network.portal.PortalPositionCorrectionPayload;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class PortalMovementPackets {
  private PortalMovementPackets() {}

  static void registerEntityCorrection(ClientNetworking.Registration registration) {
    registration.register(PortalEntityCorrectionPayload.TYPE, (packet, client) -> {
      var entity = client.level == null ? null : client.level.getEntity(packet.entityId());
      if (entity == null || !entity.getUUID().equals(packet.entityUuid())) return;
      // The preceding TeleportEntity in this bundle has set the native baseline, even
      // when a predicted projectile crossing suppressed its normal position update.
      var position = entity.getPositionCodec().getBase();
      RemotePortalInterpolation.finishAccepted(entity);
      ClientPortalMovement.corrected(entity);
      var velocity = packet.velocity();
      if (EntityPortalState.of(entity).hasPredictions()) {
        PortalEntityMovement.cancelPredictions(entity);
        EntityMotion.snap(entity, position, entity.getYRot(), entity.getXRot(), velocity);
      } else entity.lerpMotion(velocity.x, velocity.y, velocity.z);
      entity.getSelfAndPassengers().forEach(member -> EntityPortalState.of(member).resetCamera());
      if (ClientPortalMovement.carriesLocalCamera(entity)) PortalCameraController.resetCameraFrame();
      PortalixClient.carryController().teleport(entity, position);
    });
  }

  static PortalPositionCorrectionPayload ownerCorrection(EntityPortalCrossingPayload packet) {
    return new PortalPositionCorrectionPayload(packet.resumeLoadingAt(), 0, packet.velocity());
  }

  static void setPosition(Entity entity, Vec3 position) {
    entity.setPos(position);
    if (entity instanceof RemotePortalInterpolation.Attachment attachment)
      attachment.portalix$clearAttachAnimation();
  }

  static void resetMinecartInterpolation(Entity entity) {}

  static Vec3 previousPosition(Entity entity) {
    return new Vec3(entity.xo, entity.yo, entity.zo);
  }

  static void restorePreviousPose(Entity entity, Vec3 previous, float oldYaw, float oldPitch) {
    entity.xOld = entity.xo = previous.x;
    entity.yOld = entity.yo = previous.y;
    entity.zOld = entity.zo = previous.z;
    entity.yRotO = oldYaw;
    entity.xRotO = oldPitch;
  }
}
