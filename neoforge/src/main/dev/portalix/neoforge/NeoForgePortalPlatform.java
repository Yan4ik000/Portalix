package dev.portalix.neoforge;

import dev.portalix.compat.java.ScopedValue;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.platform.PortalPlatform;
import dev.portalix.portal.camera.PortalCameraDistance;
import java.util.Collection;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class NeoForgePortalPlatform implements PortalPlatform {
  private static final ScopedValue<ChunkWatchEvent.Sent> RESUMED_WATCH = ScopedValue.newInstance();

  @Override
  public boolean canPlayerReceive(ServerPlayer player, CustomPacketPayload.Type<?> type) {
    return player.connection.hasChannel(type);
  }

  @Override
  public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
    PacketDistributor.sendToPlayer(player, payload);
  }

  @Override
  public float maximumCameraDistance(ServerPlayer player, int requestedDistance) {
    // NeoForge only fires the camera distance event on the client.
    return Math.max(PortalCameraDistance.limit(player), requestedDistance);
  }

  @Override
  public Collection<ServerPlayer> trackingPlayers(Entity entity) {
    return ((ServerLevel) entity.level()).getChunkSource().chunkMap.getPlayersWatching(entity);
  }

  @Override
  public boolean beforeBlockBreak(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    return NeoForgePortalAccess.beforeBlockBreak(level, player, pos, state);
  }

  @Override
  public boolean placeBlocks(ServerLevel level, ServerPlayer player, BooleanSupplier write) {
    // Capture also defers onPlace, including consumption of a pumpkin by a golem.
    if (level.captureBlockSnapshots || level.restoringBlockSnapshots) return false;
    var pending = level.capturedBlockSnapshots;
    int start = pending.size();
    List<BlockSnapshot> changes;
    level.captureBlockSnapshots = true;
    try {
      if (!write.getAsBoolean()) return false;
      changes = List.copyOf(pending.subList(start, pending.size()));
    } finally {
      level.captureBlockSnapshots = false;
      pending.subList(start, pending.size()).clear();
    }
    if (changes.isEmpty()) return false;
    boolean denied = changes.size() == 1
        ? EventHooks.onBlockPlace(player, changes.getFirst(), Direction.UP)
        : EventHooks.onMultiBlockPlace(player, changes, Direction.UP);
    if (denied) {
      level.restoringBlockSnapshots = true;
      try {
        for (var change : changes.reversed()) {
          // Remove the staged inventory before restoring the previous cell.
          level.getChunkAt(change.getPos()).removeBlockEntity(change.getPos());
          change.restore();
        }
      } finally {
        level.restoringBlockSnapshots = false;
      }
      return false;
    }
    for (var change : changes) {
      var pos = change.getPos();
      var state = level.getBlockState(pos);
      state.onPlace(level, pos, change.getState(), false);
      level.markAndNotifyBlock(pos, level.getChunkAt(pos), change.getState(), state, change.getFlags(), 512);
    }
    return true;
  }

  @Override
  public void publishBlockDrops(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity,
      List<ItemStack> drops) {
    List<ItemEntity> captured;
    Block.beginCapturingDrops();
    try {
      drops.forEach(stack -> Block.popResource(level, pos, stack));
    } finally {
      captured = Block.stopCapturingDrops();
    }
    CommonHooks.handleBlockDrops(level, pos, state, entity, captured, player, ItemStack.EMPTY);
  }

  @Override
  public void resumeChunkWatch(ServerPlayer player, LevelChunk chunk) {
    var event = new ChunkWatchEvent.Sent(player, chunk, ServerLevels.of(player));
    ScopedValue.where(RESUMED_WATCH, event).run(() -> NeoForge.EVENT_BUS.post(event));
  }

  public static boolean isResumedWatch(ChunkWatchEvent.Sent event) {
    return RESUMED_WATCH.isBound() && RESUMED_WATCH.get() == event;
  }

  @Override
  public void endChunkWatch(ServerPlayer player, ServerLevel level, ChunkPos chunk) {
    EventHooks.fireChunkUnWatch(player, chunk, level);
  }

  @Override
  public void syncPortalData(Entity entity) {
    NeoForgePortalData.sync(entity);
  }

  @Override
  public boolean refreshPlayerFluids(ServerPlayer player) {
    return NeoForgePortalAccess.refreshPlayerFluids(player);
  }
}
