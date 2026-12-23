package dev.portalix.neoforge.client;

import dev.portalix.client.ClientNetworking;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import dev.portalix.neoforge.NeoForgeNetworking;

final class NeoForgeClientNetworking implements ClientNetworking.Registration {
  @Override
  public <T extends CustomPacketPayload> void register(
      CustomPacketPayload.Type<T> type, BiConsumer<T, Minecraft> receiver) {
    NeoForgeNetworking.onClient(type, payload -> receiver.accept(payload, Minecraft.getInstance()));
  }
}
