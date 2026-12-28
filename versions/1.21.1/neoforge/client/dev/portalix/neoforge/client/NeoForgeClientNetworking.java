package dev.portalix.neoforge.client;

import dev.portalix.client.ClientNetworking;
import dev.portalix.neoforge.NeoForgeNetworking;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.PaperRegistries;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class NeoForgeClientNetworking implements ClientNetworking.Registration {
  static void registerHandlers(IEventBus bus) {
    ClientNetworking.register(new NeoForgeClientNetworking());
    bus.addListener((RegisterPayloadHandlersEvent event) -> {
      var registrar = event.registrar(Integer.toString(ModNetworking.PROTOCOL_VERSION)).optional();
      registrar.configurationToClient(PaperRegistries.TYPE, PaperRegistries.CODEC, PaperConfiguration::configure);
      registrar.configurationToServer(PaperRegistries.REPLY, PaperRegistries.REPLY_CODEC,
          (payload, context) -> context.disconnect(PaperRegistries.incompatibleMessage()));
    });
  }

  @Override
  public <T extends CustomPacketPayload> void register(
      CustomPacketPayload.Type<T> type, BiConsumer<T, Minecraft> receiver) {
    NeoForgeNetworking.onClient(type, payload -> receiver.accept(payload, Minecraft.getInstance()));
  }
}
