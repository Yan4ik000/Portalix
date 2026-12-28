package dev.portalix.paper.network;

import dev.portalix.PortalixMod;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.PaperRegistries;
import io.netty.handler.codec.DecoderException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

public final class PaperHandshake implements ConfigurationTask {
  private static final CustomPacketPayload.Type<?> REGISTER = PaperPayloads.type("minecraft:register");
  private static final CustomPacketPayload.Type<?> COMMON_VERSION = PaperPayloads.type("c:version");
  private static final CustomPacketPayload.Type<?> COMMON_REGISTER = PaperPayloads.type("c:register");
  private static final Type TASK = new Type(PaperRegistries.TYPE.id().toString());
  public static final int PING = TASK.id().hashCode();
  private static final int VERSION = 1;
  private Set<CustomPacketPayload.Type<?>> channels = Set.of();
  private boolean advertised;

  public interface Listener {
    void portalix$finish(Type task);
  }

  public void advertise(ServerConfigurationPacketListenerImpl listener) {
    advertised = false;
    channels = Set.of();
    // NeoForge checks for mandatory channels as soon as the server brand arrives.
    send(listener::send, REGISTER, buffer -> buffer.writeBytes(
        ("c:version\0c:register\0" + PaperRegistries.REPLY.id()).getBytes(StandardCharsets.UTF_8)));
  }

  @Override
  public Type type() {
    return TASK;
  }

  @Override
  public void start(Consumer<Packet<?>> sender) {
    // Even an unmodded client answers a ping. At this point any supported client
    // has announced its configuration channels in response to minecraft:register.
    sender.accept(new ClientboundPingPacket(PING));
  }

  public void onPong(ServerConfigurationPacketListenerImpl listener) {
    if (!advertised) {
      listener.disconnect(PaperRegistries.incompatibleMessage());
      return;
    }
    registerPlayChannels(listener);
    send(listener::send, PaperRegistries.TYPE, buffer -> PaperRegistries.CODEC.encode(buffer, PaperRegistries.snapshot()));
  }

  public static void registerPlayChannels(ServerConfigurationPacketListenerImpl listener) {
    send(listener::send, COMMON_VERSION, buffer -> buffer.writeVarIntArray(new int[] {VERSION}));
    send(listener::send, COMMON_REGISTER, buffer -> {
      buffer.writeVarInt(VERSION);
      buffer.writeUtf("play");
      var channels = PaperNetworking.serverboundChannels();
      buffer.writeVarInt(channels.size());
      for (var channel : channels) buffer.writeUtf(channel.id().toString());
    });
  }

  private static void send(Consumer<Packet<?>> sender, CustomPacketPayload.Type<?> type,
      Consumer<FriendlyByteBuf> encoder) {
    sender.accept(new ClientboundCustomPayloadPacket(PaperPayloads.encode(type, encoder)));
  }

  public boolean receive(ServerConfigurationPacketListenerImpl listener, DiscardedPayload payload) {
    var type = payload.type();
    if (type.equals(REGISTER)) {
      // Paper must still receive the original registration for other plugins.
      for (String id : PaperPayloads.registration(payload).split("\0")) {
        if (id.equals(PaperRegistries.TYPE.id().toString())) advertised = true;
      }
      return false;
    }
    if (!type.equals(COMMON_VERSION) && !type.equals(COMMON_REGISTER) && !type.equals(PaperRegistries.REPLY))
      return false;
    var data = PaperPayloads.data(payload);
    try {
      receive(listener, type, new FriendlyByteBuf(data));
    } finally {
      data.release();
    }
    return true;
  }

  private void receive(ServerConfigurationPacketListenerImpl listener, CustomPacketPayload.Type<?> type,
      FriendlyByteBuf buffer) {
    if (type.equals(COMMON_VERSION)) {
      if (Arrays.stream(buffer.readVarIntArray()).noneMatch(version -> version == VERSION))
        throw new DecoderException("Unsupported common networking version");
    } else if (type.equals(COMMON_REGISTER)) {
      if (buffer.readVarInt() != VERSION || !"play".equals(buffer.readUtf()))
        throw new DecoderException("Unexpected common channel registration");
      var accepted = new HashSet<CustomPacketPayload.Type<?>>();
      int count = buffer.readVarInt();
      if (count < 0 || count > buffer.readableBytes()) throw new DecoderException("Invalid channel count");
      for (int i = 0; i < count; i++) {
        var channel = PaperPayloads.type(buffer.readUtf());
        if (channel.id().getNamespace().equals(PortalixMod.MOD_ID)) accepted.add(channel);
      }
      channels = Set.copyOf(accepted);
    } else {
      int version = PaperRegistries.REPLY_CODEC.decode(buffer).version();
      if (version != ModNetworking.PROTOCOL_VERSION || buffer.isReadable() || !PaperNetworking.accepts(channels)) {
        listener.disconnect(PaperRegistries.incompatibleMessage());
        return;
      }
      ((Listener) listener).portalix$finish(TASK);
    }
    if (buffer.isReadable()) throw new DecoderException("Trailing data in " + type.id());
  }

  public boolean canReceive(CustomPacketPayload.Type<?> type) {
    return channels.contains(type);
  }
}
