package dev.portalix.client.particle;

import dev.portalix.network.portal.PortalPickupPayload;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;

public final class PortalPickupEvent extends ClientboundTakeItemEntityPacket {
  private final PortalPickupPayload route;

  private PortalPickupEvent(PortalPickupPayload route) {
    super(route.itemId(), route.playerId(), route.amount());
    this.route = route;
  }

  public static void handle(ClientPacketListener connection, PortalPickupPayload route) {
    connection.handleTakeItemEntity(new PortalPickupEvent(route));
  }

  public static PortalPickupPayload route(ClientboundTakeItemEntityPacket packet) {
    return packet instanceof PortalPickupEvent event ? event.route : null;
  }
}
