package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import dev.portalix.network.PayloadCodecs;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record PortalPositionCorrectionPayload(long resumeLoadingAt, int arrivalRadius, Vec3 velocity)
    implements CustomPacketPayload {
  public PortalPositionCorrectionPayload(long resumeLoadingAt, int arrivalRadius) {
    this(resumeLoadingAt, arrivalRadius, Vec3.ZERO);
  }

  public static final Type<PortalPositionCorrectionPayload> TYPE =
      new Type<>(PortalixMod.id("portal_position_correction"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalPositionCorrectionPayload> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.VAR_LONG, PortalPositionCorrectionPayload::resumeLoadingAt,
          ByteBufCodecs.VAR_INT, PortalPositionCorrectionPayload::arrivalRadius,
          PayloadCodecs.VEC3, PortalPositionCorrectionPayload::velocity,
          PortalPositionCorrectionPayload::new);

  @Override
  public Type<PortalPositionCorrectionPayload> type() {
    return TYPE;
  }
}
