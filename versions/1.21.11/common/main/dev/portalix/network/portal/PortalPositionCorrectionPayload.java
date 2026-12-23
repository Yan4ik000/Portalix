package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record PortalPositionCorrectionPayload(long resumeLoadingAt, int arrivalRadius) implements CustomPacketPayload {
  public static final Type<PortalPositionCorrectionPayload> TYPE =
      new Type<>(PortalixMod.id("portal_position_correction"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalPositionCorrectionPayload> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.VAR_LONG, PortalPositionCorrectionPayload::resumeLoadingAt,
          ByteBufCodecs.VAR_INT, PortalPositionCorrectionPayload::arrivalRadius,
          PortalPositionCorrectionPayload::new);

  @Override
  public Type<PortalPositionCorrectionPayload> type() {
    return TYPE;
  }
}
