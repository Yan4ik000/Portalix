package dev.portalix.compat.minecraft;

import dev.portalix.server.portal.PlayerPortalMoveState;
import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

// Keep the liveness check on Netty, but queue the clock update behind prior movement packets.
public final class OrderedKeepAlive extends ServerboundKeepAlivePacket {
  private OrderedKeepAlive(long sentAt) {
    super(sentAt);
  }

  public static void acknowledge(MinecraftServer server, ServerGamePacketListenerImpl listener, long sentAt) {
    var acknowledgement = new OrderedKeepAlive(sentAt);
    var processor = server.packetProcessor();
    if (processor.isSameThread()) acknowledgement.handle(listener);
    else processor.scheduleIfPossible(listener, acknowledgement);
  }

  @Override
  public void handle(ServerCommonPacketListener listener) {
    var player = ((ServerGamePacketListenerImpl) listener).player;
    PlayerPortalMoveState.of(player).acknowledgeKeepAlive(getId());
  }
}
