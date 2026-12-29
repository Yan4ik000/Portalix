package dev.portalix.client.particle;

import dev.portalix.network.portal.PortalPickupPayload;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;

public record PortalPickupEvent(ClientboundTakeItemEntityPacket packet, PortalPickupPayload route) {
  private static final ScopedValue<PortalPickupEvent> ACTIVE = ScopedValue.newInstance();

  public static void handle(ClientPacketListener connection, PortalPickupPayload route) {
    var packet = new ClientboundTakeItemEntityPacket(route.itemId(), route.playerId(), route.amount());
    ScopedValue.where(ACTIVE, new PortalPickupEvent(packet, route))
        .run(() -> connection.handleTakeItemEntity(packet));
  }

  public static PortalPickupPayload route(ClientboundTakeItemEntityPacket packet) {
    // A listener can handle another pickup while this one is still being dispatched.
    if (!ACTIVE.isBound()) return null;
    var event = ACTIVE.get();
    return packet == event.packet ? event.route : null;
  }
}
