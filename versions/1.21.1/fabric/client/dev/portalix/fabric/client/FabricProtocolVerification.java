package dev.portalix.fabric.client;

import dev.portalix.fabric.mixin.client.FabricProtocolPacketListenerAccessor;
import dev.portalix.network.PaperRegistries;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.impl.registry.sync.RemapException;
import net.minecraft.client.multiplayer.ClientPacketListener;

final class FabricProtocolVerification {
  private FabricProtocolVerification() {}

  static void registerPaper() {
    PayloadTypeRegistry.configurationS2C().register(PaperRegistries.TYPE, PaperRegistries.CODEC);
    PayloadTypeRegistry.configurationC2S().register(PaperRegistries.REPLY, PaperRegistries.REPLY_CODEC);
    ClientConfigurationNetworking.registerGlobalReceiver(PaperRegistries.TYPE, (payload, context) ->
        context.client().execute(() -> {
          var listener = (FabricProtocolPacketListenerAccessor) context.networkHandler();
          if (listener.portalix$connection().isConnected())
            FabricPaperProtocol.configure(payload, context, RemapException::getText);
        }));
  }

  static void mark(ClientConfigurationNetworking.Context context, boolean verified) {
    var listener = (FabricProtocolPacketListenerAccessor) context.networkHandler();
    ((FabricProtocolState) listener.portalix$connection()).portalix$protocolVerified(verified);
  }

  static boolean verified(ClientPacketListener listener) {
    return ((FabricProtocolState) listener.getConnection()).portalix$protocolVerified();
  }
}
