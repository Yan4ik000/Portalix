package dev.portalix.compat.minecraft;

import dev.portalix.mixin.world.tracking.ServerGamePacketListenerImplAccessor;
import dev.portalix.network.portal.PortalPositionCorrectionPayload;
import dev.portalix.portal.query.PlayerPortalVisibility;
import java.util.Set;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class ServerMovementAccess {
  private ServerMovementAccess() {}

  static ClientboundMoveVehiclePacket vehiclePosition(Entity vehicle) {
    return new ClientboundMoveVehiclePacket(vehicle);
  }

  static void teleport(ServerPlayer player) {
    player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
  }

  static ClientboundPlayerPositionPacket absolute(
      ServerPlayer player, ClientboundPlayerPositionPacket teleport) {
    if (!teleport.getRelativeArguments().isEmpty())
      return new ClientboundPlayerPositionPacket(player.getX(), player.getY(), player.getZ(),
          player.getYRot(), player.getXRot(), Set.of(), teleport.getId());
    return teleport;
  }

  static PortalPositionCorrectionPayload correction(ServerPlayer player, PlayerPortalVisibility visibility) {
    return new PortalPositionCorrectionPayload(
        visibility.resumeLoadingAt(), visibility.arrivalRadius(), player.getDeltaMovement());
  }

  public static boolean readyForMovement(ServerPlayer player) {
    return !player.isChangingDimension();
  }

  public static void resetFlyingTicks(ServerPlayer player) {
    var connection = (ServerGamePacketListenerImplAccessor) player.connection;
    connection.portalix$aboveGroundTicks(0);
    connection.portalix$vehicleAboveGroundTicks(0);
  }

  static void checkFallDamage(ServerPlayer player, Entity subject, Vec3 movement) {
    if (subject == player)
      player.doCheckFallDamage(movement.x, movement.y, movement.z, subject.onGround());
  }

  static void recordKnownMovement(ServerPlayer player, Vec3 movement) {
    player.setKnownMovement(movement);
  }

  public static void suffocate(ServerLevel level, Entity entity, float amount) {
    entity.hurt(entity.damageSources().inWall(), amount);
  }
}
