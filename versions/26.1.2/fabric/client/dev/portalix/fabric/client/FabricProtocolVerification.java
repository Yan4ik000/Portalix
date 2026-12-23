package dev.portalix.fabric.client;

import dev.portalix.PortalixMod;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.client.multiplayer.ClientPacketListener;

final class FabricProtocolVerification {
  private static final PacketContext.Key<Boolean> VERIFIED =
      PacketContext.key(PortalixMod.id("protocol_verified"));

  private FabricProtocolVerification() {}

  static void mark(ClientConfigurationNetworking.Context context, boolean verified) {
    context.packetContext().set(VERIFIED, verified);
  }

  static boolean verified(ClientPacketListener listener) {
    return listener.getPacketContext().orElse(VERIFIED, false);
  }
}
