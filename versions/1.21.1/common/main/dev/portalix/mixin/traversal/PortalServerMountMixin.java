package dev.portalix.mixin.traversal;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.compat.minecraft.ServerPlayerMotion;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.portal.traversal.PortalPassagePose;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
abstract class PortalServerMountMixin {
  @WrapOperation(
      method = "startRiding",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"),
      require = 1, allow = 1)
  private void portalix$captureMountPosition(
      ServerGamePacketListenerImpl listener, double x, double y, double z, float yaw, float pitch,
      Operation<Void> original) {
    var player = (ServerPlayer) (Object) this;
    if (!PortalPassagePose.compact(player) && !PlayerPortalVisibility.of(player).hasReadyLinks()) {
      original.call(listener, x, y, z, yaw, pitch);
      return;
    }
    // Applying a rider's new position before the mount lets the client replay it as an on-foot move.
    var teleport = ServerPlayerMotion.captureMountPosition(player,
        () -> original.call(listener, x, y, z, yaw, pitch));
    if (teleport != null) listener.send(new ClientboundBundlePacket(
        List.of(teleport, new ClientboundSetPassengersPacket(player.getVehicle()))));
  }
}
