package dev.portalix.test;

import dev.portalix.test.mixin.ServerGamePacketListenerImplAccessor;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;

final class MovementTestPackets {
  private MovementTestPackets() {}

  static void sendIndependentPlayerMove(ServerGamePacketListenerImpl connection, Vec3 position) {
    connection.handleClientTickEnd(ServerboundClientTickEndPacket.INSTANCE);
    connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(position, false, false));
  }

  static ServerboundMoveVehiclePacket vehicleMove(Vec3 position) {
    return new ServerboundMoveVehiclePacket(PositionAndRotation.of(position, 0, 0), false);
  }

  static ServerboundAcceptTeleportationPacket teleportAcceptance(ServerPlayer player) {
    var access = (ServerGamePacketListenerImplAccessor) player.connection;
    var position = access.portalix$teleportPosition();
    return new ServerboundAcceptTeleportationPacket(access.portalix$teleportId(),
        position.x, position.y, position.z, player.getYRot(), player.getXRot());
  }
}
