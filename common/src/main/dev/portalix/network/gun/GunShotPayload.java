package dev.portalix.network.gun;

import dev.portalix.PortalixMod;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.PayloadCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

/**
 * Broadcast when a portal gun fires. {@code firedServerTick} records the world's
 * {@code level.getGameTime()} at launch (not {@code server.getTickCount()}).
 */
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
    PortalGunVariant variant)
    implements CustomPacketPayload {
  public enum End { BLOCK, MISS, WATER }

  public static final Type<GunShotPayload> TYPE = new Type<>(PortalixMod.id("shot"));
  public static final StreamCodec<RegistryFriendlyByteBuf, GunShotPayload> CODEC =
      CustomPacketPayload.codec(
          (payload, buffer) -> {
            buffer.writeVarInt(payload.playerId);
            PayloadCodecs.VEC3.encode(buffer, payload.start);
            PayloadCodecs.VEC3.encode(buffer, payload.end);
            PayloadCodecs.SHOT_END.encode(buffer, payload.endKind);
            buffer.writeBoolean(payload.orange);
            PayloadCodecs.VEC3.encode(buffer, payload.launchDirection);
            buffer.writeLong(payload.firedServerTick);
            buffer.writeVarInt(payload.impactAfterTicks);
            buffer.writeLong(payload.sequence);
            PayloadCodecs.VARIANT.encode(buffer, payload.variant);
          },
          buffer ->
              new GunShotPayload(
                  buffer.readVarInt(),
                  PayloadCodecs.VEC3.decode(buffer),
                  PayloadCodecs.VEC3.decode(buffer),
                  PayloadCodecs.SHOT_END.decode(buffer),
                  buffer.readBoolean(),
                  PayloadCodecs.VEC3.decode(buffer),
                  buffer.readLong(),
                  buffer.readVarInt(),
                  buffer.readLong(),
                  PayloadCodecs.VARIANT.decode(buffer)));

  @Override
  public Type<GunShotPayload> type() {
    return TYPE;
  }
}
