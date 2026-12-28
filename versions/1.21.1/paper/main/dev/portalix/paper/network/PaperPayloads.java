package dev.portalix.paper.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

public final class PaperPayloads {
  private PaperPayloads() {}

  public static void ensureServerThread(ServerboundPongPacket packet,
      ServerConfigurationPacketListenerImpl listener, MinecraftServer server) {
    PacketUtils.ensureRunningOnSameThread(packet, listener, server);
  }

  static Type<?> type(String id) {
    return new Type<>(ResourceLocation.parse(id));
  }

  static DiscardedPayload encode(Type<?> type, Consumer<FriendlyByteBuf> encoder) {
    var buffer = new FriendlyByteBuf(Unpooled.buffer());
    encoder.accept(buffer);
    return new DiscardedPayload(type.id(), buffer);
  }

  static String registration(DiscardedPayload payload) {
    return payload.data().toString(StandardCharsets.UTF_8);
  }

  // Only take ownership for messages that will not reach Paper's handler.
  static ByteBuf data(DiscardedPayload payload) {
    return payload.data();
  }
}
