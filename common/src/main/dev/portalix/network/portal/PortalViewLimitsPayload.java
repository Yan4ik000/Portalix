package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import dev.portalix.portal.PortalViewLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record PortalViewLimitsPayload(PortalViewLimits limits) implements CustomPacketPayload {
  public static final Type<PortalViewLimitsPayload> TYPE = new Type<>(PortalixMod.id("portal_view_limits"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalViewLimitsPayload> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.VAR_INT, payload -> payload.limits.maxOwnRadius(),
          ByteBufCodecs.VAR_INT, payload -> payload.limits.maxOtherRadius(),
          ByteBufCodecs.VAR_INT, payload -> payload.limits.maxRecursionDepth(),
          (own, other, depth) -> new PortalViewLimitsPayload(new PortalViewLimits(own, other, depth)));

  @Override
  public Type<? extends CustomPacketPayload> type() {
    return TYPE;
  }
}
