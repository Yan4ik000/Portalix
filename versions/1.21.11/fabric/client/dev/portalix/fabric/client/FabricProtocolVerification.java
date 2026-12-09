package dev.portalix.fabric.client;

import dev.portalix.fabric.mixin.client.FabricProtocolPacketListenerAccessor;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.minecraft.client.multiplayer.ClientPacketListener;

final class FabricProtocolVerification {
  private FabricProtocolVerification() {}

  static void mark(ClientConfigurationNetworking.Context context, boolean verified) {
    var listener = (FabricProtocolPacketListenerAccessor) context.networkHandler();
    ((FabricProtocolState) listener.portalix$connection()).portalix$protocolVerified(verified);
  }

  static boolean verified(ClientPacketListener listener) {
    return ((FabricProtocolState) listener.getConnection()).portalix$protocolVerified();
  }
}
