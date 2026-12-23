package dev.portalix.client.mixin.camera;

import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.ClientPortalMovement;
import dev.portalix.portal.traversal.EntityPortalState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class PortalCameraCorrectionMixin {
  @Inject(method = "handleMovePlayer", at = @At("RETURN"))
  private void portalix$playerCorrection(
      ClientboundPlayerPositionPacket packet, CallbackInfo callback) {
    ClientPortalMovement.positionCorrected();
  }

  // TeleportEntity is also used for ordinary remote motion in 1.21.1.
  @Inject(method = "handleMoveVehicle", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/Entity;absMoveTo(DDDFF)V", shift = At.Shift.AFTER))
  private void portalix$vehicleCorrection(
      ClientboundMoveVehiclePacket packet, CallbackInfo callback) {
    Minecraft.getInstance().player.getRootVehicle().getSelfAndPassengers()
        .forEach(member -> EntityPortalState.of(member).resetCamera());
    PortalCameraController.resetCameraFrame();
  }
}
