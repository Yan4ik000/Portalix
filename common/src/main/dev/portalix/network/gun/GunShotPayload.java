package dev.portalix.network.gun;

import dev.portalix.PortalixMod;
import dev.portalix.item.PortalixVariant;
import dev.portalix.network.PayloadCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record GunShotPayload(
    int playerId,
    Vec3 start,
    Vec3 end,
    End endKind,
    boolean orange,
    Vec3 launchDirection,
    long firedServerTick,
    int impactAfterTicks,
    long sequence,
    PortalixVariant variant)
    implements CustomPacketPayload {
  public enum End { BLOCK, MISS, WATER }

  public static final Type<GunShotPayload> TYPE = new Type<>(PortalixMod.id("shot"));
  public static final StreamCodec<RegistryFriendlyByteBuf, GunShotPayload> CODEC =
      CustomPacketPayload.codec(
          (payload, buffer) -> {
            buffer.writeVarInt(payload.playerId);
            Vec3.STREAM_CODEC.encode(buffer, payload.start);
            Vec3.STREAM_CODEC.encode(buffer, payload.end);
            PayloadCodecs.SHOT_END.encode(buffer, payload.endKind);
            buffer.writeBoolean(payload.orange);
            Vec3.STREAM_CODEC.encode(buffer, payload.launchDirection);
            buffer.writeLong(payload.firedServerTick);
            buffer.writeVarInt(payload.impactAfterTicks);
            buffer.writeLong(payload.sequence);
            PayloadCodecs.VARIANT.encode(buffer, payload.variant);
          },
          buffer ->
              new GunShotPayload(
                  buffer.readVarInt(),
                  Vec3.STREAM_CODEC.decode(buffer),
                  Vec3.STREAM_CODEC.decode(buffer),
                  PayloadCodecs.SHOT_END.decode(buffer),
                  buffer.readBoolean(),
                  Vec3.STREAM_CODEC.decode(buffer),
                  buffer.readLong(),
                  buffer.readVarInt(),
                  buffer.readLong(),
                  PayloadCodecs.VARIANT.decode(buffer)));

  public Type<GunShotPayload> type() {
    return TYPE;
  }
}
