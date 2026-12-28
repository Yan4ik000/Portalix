package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import dev.portalix.portal.traversal.PortalProjectileRotation;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

// Servers serving different loaders cannot rely on shared entity metadata indexes or attachments.
public record EntityPortalDataPayload(int entityId, UUID entityUuid, State state) implements CustomPacketPayload {
  public static final Type<EntityPortalDataPayload> TYPE =
      new Type<>(PortalixMod.id("portal_entity_data"));
  public static final StreamCodec<RegistryFriendlyByteBuf, EntityPortalDataPayload> CODEC =
      CustomPacketPayload.codec(
          (packet, buffer) -> {
            buffer.writeVarInt(packet.entityId);
            buffer.writeUUID(packet.entityUuid);
            switch (packet.state) {
              case PlayerPose pose -> {
                buffer.writeByte(0);
                buffer.writeFloat(pose.scale());
              }
              case ItemRotation rotation -> {
                buffer.writeByte(1);
                FriendlyByteBuf.writeQuaternion(buffer, new Quaternionf(rotation.rotation()));
              }
            }
          },
          buffer -> new EntityPortalDataPayload(buffer.readVarInt(), buffer.readUUID(),
              switch (buffer.readUnsignedByte()) {
                case 0 -> new PlayerPose(buffer.readFloat());
                case 1 -> new ItemRotation(buffer.readQuaternion());
                default -> throw new IllegalArgumentException("Unknown portal entity data");
              }));

  public sealed interface State permits PlayerPose, ItemRotation {}

  public record PlayerPose(float scale) implements State {
    public PlayerPose {
      if (!(scale > 0 && scale <= 1)) throw new IllegalArgumentException("Invalid portal pose scale: " + scale);
    }
  }

  public record ItemRotation(Quaternionfc rotation) implements State {
    public ItemRotation {
      if (!PortalProjectileRotation.isValid(rotation))
        throw new IllegalArgumentException("Invalid portal item rotation");
      rotation = new Quaternionf(rotation);
    }
  }

  @Override
  public Type<EntityPortalDataPayload> type() {
    return TYPE;
  }
}
