package dev.portalix.paper;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.PlayerFluidContact;
import dev.portalix.paper.network.PaperNetworking;
import dev.portalix.paper.world.PaperChunkView;
import dev.portalix.platform.PortalPlatform;
import dev.portalix.portal.camera.PortalCameraDistance;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import dev.portalix.portal.traversal.PortalPassengerGroup;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.CraftChunk;
import org.jspecify.annotations.Nullable;

public final class PaperPortalPlatform implements PortalPlatform {
  @Override
  public boolean canPlayerReceive(ServerPlayer player, CustomPacketPayload.Type<?> type) {
    return PaperNetworking.canPlayerReceive(player, type);
  }

  @Override
  public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
    PaperNetworking.sendToPlayer(player, payload);
  }

  @Override
  public float maximumCameraDistance(ServerPlayer player, int requestedDistance) {
    return Math.max(PortalCameraDistance.limit(player), requestedDistance);
  }

  @Override
  public Collection<ServerPlayer> trackingPlayers(Entity entity) {
    var tracker = ((ServerLevel) entity.level()).getChunkSource().chunkMap.entityMap.get(entity.getId());
    if (tracker == null || tracker.seenBy.isEmpty()) return List.of();
    var players = new ArrayList<ServerPlayer>(tracker.seenBy.size());
    for (var connection : tracker.seenBy) players.add(connection.getPlayer());
    return players;
  }

  @Override
  public boolean beforePortalCrossing(List<PortalPassengerGroup.Arrival> convoy) {
    return PaperPlayerTeleport.allowCrossing(convoy);
  }

  @Override
  public boolean beforeBlockBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    return PaperBlockEvents.canLift(level, player, pos);
  }

  @Override
  public @Nullable ClearanceDrops beforeBlockClearance(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    return PaperBlockEvents.clearance(level, player, pos, state);
  }

  @Override
  public boolean placeBlocks(ServerLevel level, ServerPlayer player, BooleanSupplier write) {
    return PaperBlockEvents.place(level, player, write);
  }

  @Override
  public void publishBlockDrops(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity,
      List<ItemStack> drops) {
    PaperBlockEvents.drop(level, player, pos, state, entity, drops);
  }

  @Override
  public void forgetChunk(ServerPlayer player, ServerLevel level, ChunkPos chunk) {
    PaperChunkView.unwatch(player, level, ChunkPositions.pack(chunk));
    PortalPlatform.super.forgetChunk(player, level, chunk);
    if (PlayerChunkUnloadEvent.getHandlerList().getRegisteredListeners().length != 0) {
      // Retirement can outlive the holder. A Bukkit lookup would reload the column.
      var forgotten = new CraftChunk(level, ChunkPositions.x(chunk), ChunkPositions.z(chunk));
      new PlayerChunkUnloadEvent(forgotten, player.getBukkitEntity()).callEvent();
    }
  }

  @Override
  public void syncPortalData(Entity entity) {
    PaperPortalData.sync(entity);
  }

  @Override
  public boolean refreshPlayerFluids(ServerPlayer player) {
    return PlayerFluidContact.refresh(player);
  }
}
