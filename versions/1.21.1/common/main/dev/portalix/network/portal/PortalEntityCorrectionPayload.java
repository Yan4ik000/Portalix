package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import dev.portalix.network.PayloadCodecs;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

// 1.21.1 uses TeleportEntity for ordinary tracking too, and omits the corrected velocity.
public record PortalEntityCorrectionPayload(int entityId, UUID entityUuid, Vec3 velocity)
    implements CustomPacketPayload {
  public static final Type<PortalEntityCorrectionPayload> TYPE =
      new Type<>(PortalixMod.id("portal_entity_correction"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalEntityCorrectionPayload> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.VAR_INT, PortalEntityCorrectionPayload::entityId,
          UUIDUtil.STREAM_CODEC, PortalEntityCorrectionPayload::entityUuid,
          PayloadCodecs.VEC3, PortalEntityCorrectionPayload::velocity,
          PortalEntityCorrectionPayload::new);

  @Override
  public Type<PortalEntityCorrectionPayload> type() {
    return TYPE;
  }
}
