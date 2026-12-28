package dev.portalix.neoforge.client;

import dev.portalix.client.ClientNetworking;
import dev.portalix.neoforge.NeoForgeNetworking;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;

final class NeoForgeClientNetworking implements ClientNetworking.Registration {
  static void registerHandlers(IEventBus bus) {
    ClientNetworking.register(new NeoForgeClientNetworking());
  }

  @Override
  public <T extends CustomPacketPayload> void register(
      CustomPacketPayload.Type<T> type, BiConsumer<T, Minecraft> receiver) {
    NeoForgeNetworking.onClient(type, payload -> receiver.accept(payload, Minecraft.getInstance()));
  }
}
