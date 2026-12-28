package dev.portalix.paper.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

public final class PaperPayloads {
  private PaperPayloads() {}

  public static void ensureServerThread(ServerboundPongPacket packet,
      ServerConfigurationPacketListenerImpl listener, MinecraftServer server) {
    PacketUtils.ensureRunningOnSameThread(packet, listener, server.packetProcessor());
  }

  static Type<?> type(String id) {
    return new Type<>(Identifier.parse(id));
  }

  static DiscardedPayload encode(Type<?> type, Consumer<FriendlyByteBuf> encoder) {
    var buffer = new FriendlyByteBuf(Unpooled.buffer());
    try {
      encoder.accept(buffer);
      return new DiscardedPayload(type.id(), ByteBufUtil.getBytes(buffer));
    } finally {
      buffer.release();
    }
  }

  static String registration(DiscardedPayload payload) {
    return new String(payload.data(), StandardCharsets.UTF_8);
  }

  static ByteBuf data(DiscardedPayload payload) {
    return Unpooled.wrappedBuffer(payload.data());
  }
}
