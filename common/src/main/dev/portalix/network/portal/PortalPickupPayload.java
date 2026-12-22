package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import dev.portalix.network.PayloadCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public record PortalPickupPayload(int itemId, int playerId, int amount, Vec3 entry, Vec3 exit)
    implements CustomPacketPayload {
  public static final Type<PortalPickupPayload> TYPE = new Type<>(PortalixMod.id("portal_pickup"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalPickupPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, PortalPickupPayload::itemId,
      ByteBufCodecs.VAR_INT, PortalPickupPayload::playerId,
      ByteBufCodecs.VAR_INT, PortalPickupPayload::amount,
      PayloadCodecs.VEC3, PortalPickupPayload::entry,
      PayloadCodecs.VEC3, PortalPickupPayload::exit,
      PortalPickupPayload::new);

  @Override
  public Type<PortalPickupPayload> type() {
    return TYPE;
  }
}
