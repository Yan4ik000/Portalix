package dev.portalix.fabric.client;

import dev.portalix.client.ClientNetworking;
import dev.portalix.network.PaperRegistries;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.impl.registry.sync.RemapException;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

final class FabricClientNetworking implements ClientNetworking.Registration {
  FabricClientNetworking() {
    PayloadTypeRegistry.clientboundConfiguration().register(PaperRegistries.TYPE, PaperRegistries.CODEC);
    PayloadTypeRegistry.serverboundConfiguration().register(PaperRegistries.REPLY, PaperRegistries.REPLY_CODEC);
    ClientConfigurationNetworking.registerGlobalReceiver(PaperRegistries.TYPE, (payload, context) ->
        context.client().execute(() -> {
          if (context.packetListener().isAcceptingMessages())
            FabricPaperProtocol.configure(payload, context, RemapException::getComponent);
        }));
  }

  @Override
  public <T extends CustomPacketPayload> void register(
      CustomPacketPayload.Type<T> type, BiConsumer<T, Minecraft> receiver) {
    ClientPlayNetworking.registerGlobalReceiver(type,
        (payload, context) -> receiver.accept(payload, context.client()));
  }
}
