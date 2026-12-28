package dev.portalix.network.carry;

import dev.portalix.PortalixMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A jukebox play event with the elapsed song time retained by the block entity. */
public record CarrySongPayload(BlockPos pos, int song, long elapsedTicks) implements CustomPacketPayload {
  public static final Type<CarrySongPayload> TYPE = new Type<>(PortalixMod.id("carry_song"));
  public static final StreamCodec<RegistryFriendlyByteBuf, CarrySongPayload> CODEC =
      CustomPacketPayload.codec(
          (payload, buffer) -> {
            buffer.writeBlockPos(payload.pos);
            buffer.writeVarInt(payload.song);
            buffer.writeVarLong(payload.elapsedTicks);
          },
          buffer -> new CarrySongPayload(buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarLong()));

  @Override
  public Type<CarrySongPayload> type() {
    return TYPE;
  }
}
