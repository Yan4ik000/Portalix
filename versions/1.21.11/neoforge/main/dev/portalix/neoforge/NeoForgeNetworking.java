package dev.portalix.neoforge;

import dev.portalix.PortalixMod;
import dev.portalix.network.ModNetworking;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NeoForgeNetworking extends NetworkRegistry implements ModNetworking.Registration {
  private final PayloadRegistrar registrar;

  NeoForgeNetworking(PayloadRegistrar registrar) {
    this.registrar = registrar;
  }

  public static Set<Identifier> clientboundChannels() {
    var channels = new HashSet<Identifier>();
    for (var payload : PAYLOAD_REGISTRATIONS.get(ConnectionProtocol.PLAY).values()) {
      if (payload.id().getNamespace().equals(PortalixMod.MOD_ID) && payload.matchesFlow(PacketFlow.CLIENTBOUND))
        channels.add(payload.id());
    }
    return channels;
  }

  public static boolean canJoin(Connection connection) {
    for (var payload : PAYLOAD_REGISTRATIONS.get(ConnectionProtocol.PLAY).values()) {
      if (payload.id().getNamespace().equals(PortalixMod.MOD_ID) && payload.matchesFlow(PacketFlow.SERVERBOUND)
          && !payload.optional() && !hasChannel(connection, ConnectionProtocol.PLAY, payload.id())) return false;
    }
    return true;
  }

  @Override
  public <T extends CustomPacketPayload> void optionalBidirectional(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    registrar.optional().playBidirectional(type, codec,
        (payload, context) -> receiver.accept((ServerPlayer) context.player(), payload));
  }

  @Override
  public <T extends CustomPacketPayload> void optionalServerbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    registrar.optional().playToServer(type, codec,
        (payload, context) -> receiver.accept((ServerPlayer) context.player(), payload));
  }

  @Override
  public <T extends CustomPacketPayload> void optionalClientbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    registrar.optional().playToClient(type, codec);
  }

  @Override
  public <T extends CustomPacketPayload> void clientbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    registrar.playToClient(type, codec);
  }

  @Override
  public <T extends CustomPacketPayload> void serverbound(
      CustomPacketPayload.Type<T> type,
      StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    registrar.playToServer(type, codec,
        (payload, context) -> receiver.accept((ServerPlayer) context.player(), payload));
  }
}
