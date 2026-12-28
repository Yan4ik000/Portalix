package dev.portalix.paper.network;

import dev.portalix.network.ModNetworking;
import io.netty.handler.codec.DecoderException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.server.level.ServerPlayer;

public final class PaperNetworking implements ModNetworking.Registration {
  private static final PaperNetworking CHANNELS = new PaperNetworking();
  private final Map<Type<?>, StreamCodec<? super RegistryFriendlyByteBuf, ? extends CustomPacketPayload>>
      clientbound = new HashMap<>();
  private final Map<Type<?>, Receiver<?>> serverbound = new HashMap<>();
  private final Set<Type<?>> required = new HashSet<>();

  private PaperNetworking() {}

  public static void register() {
    ModNetworking.register(CHANNELS);
  }

  public static boolean canPlayerReceive(ServerPlayer player, CustomPacketPayload.Type<?> type) {
    return ((PaperConnection) player.connection.connection).portalix$handshake().canReceive(type);
  }

  public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
    player.connection.send(new ClientboundCustomPayloadPacket(payload));
  }

  public static CustomPacketPayload.FallbackProvider<RegistryFriendlyByteBuf> fallback(
      CustomPacketPayload.FallbackProvider<RegistryFriendlyByteBuf> original) {
    return id -> {
      var codec = CHANNELS.clientbound.get(new Type<>(id));
      return codec != null ? codec.cast() : original.create(id);
    };
  }

  public static boolean receive(ServerPlayer player, DiscardedPayload payload) {
    var receiver = CHANNELS.serverbound.get(payload.type());
    if (receiver == null) return false;
    var data = PaperPayloads.data(payload);
    try {
      receiver.receive(player, new RegistryFriendlyByteBuf(data, player.registryAccess()));
    } finally {
      data.release();
    }
    return true;
  }

  static Set<Type<?>> serverboundChannels() {
    return CHANNELS.serverbound.keySet();
  }

  static boolean accepts(Set<Type<?>> channels) {
    return channels.containsAll(CHANNELS.required);
  }

  @Override
  public <T extends CustomPacketPayload> void clientbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    optionalClientbound(type, codec);
    required.add(type);
  }

  @Override
  public <T extends CustomPacketPayload> void serverbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    optionalServerbound(type, codec, receiver);
  }

  @Override
  public <T extends CustomPacketPayload> void optionalClientbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
    if (clientbound.putIfAbsent(type, codec) != null)
      throw new IllegalStateException("Duplicate clientbound payload " + type.id());
  }

  @Override
  public <T extends CustomPacketPayload> void optionalServerbound(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    if (serverbound.putIfAbsent(type, new Receiver<>(codec, receiver)) != null)
      throw new IllegalStateException("Duplicate serverbound payload " + type.id());
  }

  @Override
  public <T extends CustomPacketPayload> void optionalBidirectional(
      CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      BiConsumer<ServerPlayer, T> receiver) {
    optionalClientbound(type, codec);
    optionalServerbound(type, codec, receiver);
  }

  private record Receiver<T extends CustomPacketPayload>(
      StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<ServerPlayer, T> handler) {
    void receive(ServerPlayer player, RegistryFriendlyByteBuf buffer) {
      T payload = codec.decode(buffer);
      if (buffer.isReadable()) throw new DecoderException("Trailing data in " + payload.type().id());
      handler.accept(player, payload);
    }
  }
}
