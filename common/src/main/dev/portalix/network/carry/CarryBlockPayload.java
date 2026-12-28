package dev.portalix.network.carry;

import dev.portalix.PortalixMod;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Identifies the block updates committed by a lift or landing. */
public record CarryBlockPayload(int entityId, UUID entityUuid, BlockPos base, int firstState, int secondState)
    implements CustomPacketPayload {
  public static final Type<CarryBlockPayload> TYPE = new Type<>(PortalixMod.id("carry_block"));
  public static final StreamCodec<RegistryFriendlyByteBuf, CarryBlockPayload> CODEC =
      CustomPacketPayload.codec(
          (payload, buffer) -> {
            buffer.writeVarInt(payload.entityId);
            buffer.writeUUID(payload.entityUuid);
            buffer.writeBlockPos(payload.base);
            buffer.writeVarInt(payload.firstState + 1);
            buffer.writeVarInt(payload.secondState + 1);
          },
          buffer -> new CarryBlockPayload(
              buffer.readVarInt(), buffer.readUUID(), buffer.readBlockPos(),
              buffer.readVarInt() - 1, buffer.readVarInt() - 1));

  public boolean placing() {
    return firstState >= 0;
  }

  public BlockState state(int part) {
    return Block.stateById(part == 0 ? firstState : secondState);
  }

  @Override
  public Type<CarryBlockPayload> type() {
    return TYPE;
  }
}
