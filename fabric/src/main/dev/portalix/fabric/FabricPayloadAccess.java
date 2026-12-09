package dev.portalix.fabric;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

final class FabricPayloadAccess {
  private FabricPayloadAccess() {}

  static <T extends CustomPacketPayload> void registerClientboundPlay(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    PayloadTypeRegistry.clientboundPlay().register(type, codec);
  }

  static <T extends CustomPacketPayload> void registerServerboundPlay(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    PayloadTypeRegistry.serverboundPlay().register(type, codec);
  }

  static <T extends CustomPacketPayload> void registerConfiguration(
      CustomPacketPayload.Type<T> type, StreamCodec<ByteBuf, T> codec) {
    PayloadTypeRegistry.clientboundConfiguration().register(type, codec);
    PayloadTypeRegistry.serverboundConfiguration().register(type, codec);
  }

  static Packet<?> configurationPacket(CustomPacketPayload payload) {
    return ServerConfigurationNetworking.createClientboundPacket(payload);
  }
}
