package dev.portalix.network;

import dev.portalix.PortalixMod;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;

public record PaperRegistries(int version, List<List<ResourceKey<?>>> entries) implements CustomPacketPayload {
  public static final Type<PaperRegistries> TYPE = new Type<>(PortalixMod.id("paper_registries"));
  public static final Type<Reply> REPLY = new Type<>(PortalixMod.id("paper_protocol"));
  public static final StreamCodec<ByteBuf, Reply> REPLY_CODEC = ByteBufCodecs.VAR_INT.map(Reply::new, Reply::version);
  public static final StreamCodec<FriendlyByteBuf, PaperRegistries> CODEC =
      CustomPacketPayload.codec(PaperRegistries::write, PaperRegistries::read);
  public static final List<Registry<?>> REGISTRIES = List.of(
      BuiltInRegistries.ITEM, BuiltInRegistries.DATA_COMPONENT_TYPE, BuiltInRegistries.ENTITY_TYPE,
      BuiltInRegistries.SOUND_EVENT, BuiltInRegistries.RECIPE_SERIALIZER);

  @Override
  public Type<PaperRegistries> type() {
    return TYPE;
  }

  public static PaperRegistries snapshot() {
    var entries = new ArrayList<List<ResourceKey<?>>>();
    for (Registry<?> registry : REGISTRIES) entries.add(keys(registry));
    return new PaperRegistries(ModNetworking.PROTOCOL_VERSION, entries);
  }

  private static <T> List<ResourceKey<?>> keys(Registry<T> registry) {
    var keys = new ArrayList<ResourceKey<?>>(registry.size());
    for (int id = 0; id < registry.size(); id++)
      keys.add(registry.getResourceKey(registry.byIdOrThrow(id)).orElseThrow());
    return List.copyOf(keys);
  }

  private void write(FriendlyByteBuf buffer) {
    buffer.writeVarInt(version);
    for (var keys : entries) {
      buffer.writeVarInt(keys.size());
      keys.forEach(buffer::writeResourceKey);
    }
  }

  private static PaperRegistries read(FriendlyByteBuf buffer) {
    int version = buffer.readVarInt();
    var entries = new ArrayList<List<ResourceKey<?>>>();
    for (var registry : REGISTRIES) {
      int count = buffer.readVarInt();
      if (count < 0 || count > registry.size()) throw new DecoderException("Invalid size for " + registry.key());
      var keys = new ArrayList<ResourceKey<?>>(count);
      for (int i = 0; i < count; i++) keys.add(buffer.readResourceKey(registry.key()));
      entries.add(keys);
    }
    return new PaperRegistries(version, entries);
  }

  public boolean compatible() {
    if (version != ModNetworking.PROTOCOL_VERSION) return false;
    for (int i = 0; i < REGISTRIES.size(); i++) {
      var registry = REGISTRIES.get(i);
      var keys = new HashSet<>(entries.get(i));
      if (keys.size() != entries.get(i).size() || !registry.registryKeySet().containsAll(keys)) return false;
      for (var key : registry.keySet()) {
        if ((key.getNamespace().equals("minecraft") || key.getNamespace().equals(PortalixMod.MOD_ID))
            && !keys.contains(ResourceKey.create(registry.key(), key))) return false;
      }
    }
    return true;
  }

  public static Component incompatibleMessage() {
    return Component.translatableWithFallback("message.portalix.protocol.incompatible",
        "Incompatible Portalix network protocol. Use matching Portalix versions on the client and server.");
  }

  public record Reply(int version) implements CustomPacketPayload {
    @Override
    public Type<Reply> type() {
      return REPLY;
    }
  }
}
