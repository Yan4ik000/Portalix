package dev.portalix.neoforge;

import dev.portalix.network.ModNetworking;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NeoForgeNetworking implements ModNetworking.Registration {
  private static final Map<CustomPacketPayload.Type<?>, Consumer<?>> CLIENT = new HashMap<>();
  private static final Set<ResourceLocation> REQUIRED_SERVERBOUND = new HashSet<>();
  private final PayloadRegistrar registrar;

  public static <T extends CustomPacketPayload> void onClient(CustomPacketPayload.Type<T> type, Consumer<T> receiver) {
    if (CLIENT.putIfAbsent(type, receiver) != null)
      throw new IllegalStateException("Duplicate client payload handler: " + type.id());
  }

  @SuppressWarnings("unchecked")
  private static <T extends CustomPacketPayload> void receiveClient(T payload, IPayloadContext context) {
    var receiver = (Consumer<T>) CLIENT.get(payload.type());
    if (receiver == null) throw new IllegalStateException("Missing client payload handler: " + payload.type().id());
    receiver.accept(payload);
  }

  NeoForgeNetworking(PayloadRegistrar registrar) {
    this.registrar = registrar;
  }

  public static Set<ResourceLocation> clientboundChannels() {
    var channels = new HashSet<ResourceLocation>();
    for (var type : CLIENT.keySet()) channels.add(type.id());
    return channels;
  }

  public static boolean canJoin(Connection connection) {
    return REQUIRED_SERVERBOUND.stream().allMatch(id ->
        NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, id));
  }

  @Override
  public <T extends CustomPacketPayload> void optionalBidirectional(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    registrar.optional().playBidirectional(type, codec, (payload, context) -> {
      if (context.flow().isClientbound()) receiveClient(payload, context);
      else receiver.accept((ServerPlayer) context.player(), payload);
    });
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
    registrar.optional().playToClient(type, codec, NeoForgeNetworking::receiveClient);
  }

  @Override
  public <T extends CustomPacketPayload> void clientbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    registrar.playToClient(type, codec, NeoForgeNetworking::receiveClient);
  }

  @Override
  public <T extends CustomPacketPayload> void serverbound(
      CustomPacketPayload.Type<T> type,
      StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    REQUIRED_SERVERBOUND.add(type.id());
    registrar.playToServer(type, codec,
        (payload, context) -> receiver.accept((ServerPlayer) context.player(), payload));
  }
}
