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
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

public final class ServerMovementAccess {
  private ServerMovementAccess() {}

  static ClientboundMoveVehiclePacket vehiclePosition(Entity vehicle) {
    return ClientboundMoveVehiclePacket.fromEntity(vehicle);
  }

  static void teleport(ServerPlayer player) {
    player.connection.teleport(new PositionMoveRotation(player.position(), player.getDeltaMovement(),
        player.getYRot(), player.getXRot()), Set.of());
  }

  static ClientboundPlayerPositionPacket absolute(
      ServerPlayer player, ClientboundPlayerPositionPacket teleport) {
    if (!teleport.relatives().isEmpty())
      return ClientboundPlayerPositionPacket.of(teleport.id(), new PositionMoveRotation(player.position(),
            player.getDeltaMovement(), player.getYRot(), player.getXRot()), Set.of());
    return teleport;
  }

  static PortalPositionCorrectionPayload correction(ServerPlayer player, PlayerPortalVisibility visibility) {
    return new PortalPositionCorrectionPayload(
        visibility.resumeLoadingAt(), visibility.arrivalRadius());
  }

  public static boolean readyForMovement(ServerPlayer player) {
    return player.connection.hasClientLoaded();
  }

  public static void resetFlyingTicks(ServerPlayer player) {
    player.connection.resetFlyingTicks();
  }

  static void checkFallDamage(ServerPlayer player, Entity subject, Vec3 movement) {
    if (!subject.isLocalInstanceAuthoritative())
      MovementEffects.checkFallDamage(subject, movement);
  }

  static void recordKnownMovement(ServerPlayer player, Vec3 movement) {
    ((ServerGamePacketListenerImplAccessor) player.connection).portalix$recordKnownMovement(movement);
  }

  public static void suffocate(ServerLevel level, Entity entity, float amount) {
    entity.hurtServer(level, entity.damageSources().inWall(), amount);
  }
}
