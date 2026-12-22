package dev.portalix.network.gun;

import dev.portalix.PortalixMod;
import dev.portalix.network.PayloadCodecs;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public record PortalImpactPayload(
    long sequence,
    Vec3 origin,
    Vec3 position,
    Vec3 normal,
    boolean orange,
    boolean placed,
    long serverTick,
    PortalGunVariant variant)
    implements CustomPacketPayload {
  public static final Type<PortalImpactPayload> TYPE =
      new Type<>(PortalixMod.id("portal_impact"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalImpactPayload> CODEC =
      CustomPacketPayload.codec(
          (payload, buffer) -> {
            buffer.writeLong(payload.sequence);
            PayloadCodecs.VEC3.encode(buffer, payload.origin);
            PayloadCodecs.VEC3.encode(buffer, payload.position);
            PayloadCodecs.VEC3.encode(buffer, payload.normal);
            buffer.writeBoolean(payload.orange);
            buffer.writeBoolean(payload.placed);
            buffer.writeLong(payload.serverTick);
            PayloadCodecs.VARIANT.encode(buffer, payload.variant);
          },
          buffer ->
              new PortalImpactPayload(
                  buffer.readLong(),
                  PayloadCodecs.VEC3.decode(buffer),
                  PayloadCodecs.VEC3.decode(buffer),
                  PayloadCodecs.VEC3.decode(buffer),
                  buffer.readBoolean(),
                  buffer.readBoolean(),
                  buffer.readLong(),
                  PayloadCodecs.VARIANT.decode(buffer)));

  @Override
  public Type<PortalImpactPayload> type() {
    return TYPE;
  }
}
