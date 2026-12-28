package dev.portalix.neoforge.client;

import dev.portalix.client.ClientNetworking;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

final class NeoForgeClientNetworking implements ClientNetworking.Registration {
  private final RegisterClientPayloadHandlersEvent event;

  private NeoForgeClientNetworking(RegisterClientPayloadHandlersEvent event) {
    this.event = event;
  }

  static void registerHandlers(IEventBus bus) {
    bus.addListener((RegisterClientPayloadHandlersEvent event) ->
        ClientNetworking.register(new NeoForgeClientNetworking(event)));
  }

  @Override
  public <T extends CustomPacketPayload> void register(
      CustomPacketPayload.Type<T> type, BiConsumer<T, Minecraft> receiver) {
    event.register(type, (payload, context) -> receiver.accept(payload, Minecraft.getInstance()));
  }
}
