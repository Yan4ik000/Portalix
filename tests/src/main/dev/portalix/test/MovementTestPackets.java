package dev.portalix.test;

import dev.portalix.test.mixin.ServerGamePacketListenerImplAccessor;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;

final class MovementTestPackets {
  private MovementTestPackets() {}

  static void sendIndependentPlayerMove(ServerGamePacketListenerImpl connection, Vec3 position) {
    connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(position, false, false));
  }

  static ServerboundMoveVehiclePacket vehicleMove(Vec3 position) {
    return new ServerboundMoveVehiclePacket(position, 0, 0, false);
  }

  static ServerboundAcceptTeleportationPacket teleportAcceptance(ServerPlayer player) {
    return new ServerboundAcceptTeleportationPacket(
        ((ServerGamePacketListenerImplAccessor) player.connection).portalix$teleportId());
  }
}
