package dev.portalix.platform;

import dev.portalix.compat.minecraft.ItemDrops;
import dev.portalix.portal.camera.PortalCameraDistance;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import java.util.Collection;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public interface PortalPlatform {
  PortalPlatform INSTANCE =
      ServiceLoader.load(PortalPlatform.class, PortalPlatform.class.getClassLoader())
          .findFirst()
          .orElseThrow();

  boolean canPlayerReceive(ServerPlayer player, CustomPacketPayload.Type<?> type);

  void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

  default float maximumCameraDistance(ServerPlayer player, int requestedDistance) {
    return PortalCameraDistance.vanilla(player);
  }

  Collection<ServerPlayer> trackingPlayers(Entity entity);

  default boolean beforePortalCrossing(List<PortalPassengerGroup.Arrival> convoy) {
    return true;
  }

  boolean beforeBlockBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state);

  // A platform may approve removal but suppress loot. Publish only once every cell is committed.
  record ClearanceDrops(boolean dropItems, Consumer<List<ItemStack>> publisher) {
    public void publish(List<ItemStack> drops) {
      publisher.accept(drops);
    }
  }

  default @Nullable ClearanceDrops beforeBlockClearance(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    if (!beforeBlockBreak(level, player, pos, state)) return null;
    return new ClearanceDrops(true, drops -> publishBlockDrops(level, player, pos, state, null, drops));
  }

  default void canceledBlockBreak(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity) {}

  default void afterBlockBreak(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity) {}

  default boolean placeBlocks(ServerLevel level, ServerPlayer player, BooleanSupplier write) {
    return write.getAsBoolean();
  }

  default void publishBlockDrops(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity,
      List<ItemStack> drops) {
    drops.forEach(stack -> Block.popResource(level, pos, stack));
    ItemDrops.afterBreak(level, pos, state, player, true);
  }

  default void resumeChunkWatch(ServerPlayer player, LevelChunk chunk) {}

  default void endChunkWatch(ServerPlayer player, ServerLevel level, ChunkPos chunk) {}

  default void forgetChunk(ServerPlayer player, ServerLevel level, ChunkPos chunk) {
    player.connection.send(new ClientboundForgetLevelChunkPacket(chunk));
  }

  default void syncPortalData(Entity entity) {}

  boolean refreshPlayerFluids(ServerPlayer player);
}
