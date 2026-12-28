package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.common.misc.NearbyPlayers.TrackedChunk;
import ca.spottedleaf.moonrise.patches.entity_tracker.EntityTrackerTrackedEntity;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.paper.world.PaperChunkView;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.server.PortalEntityTracking;
import dev.portalix.server.PortalServerEvents;
import dev.portalix.server.portal.PortalChunkTracker;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class PaperChunkMapMixin implements PortalEntityTracking.Columns, PortalChunkTracker.PrimaryTickets {
  @Shadow @Final private ServerLevel level;

  @Override
  public boolean portalix$loadsColumn(ServerPlayer player, long column) {
    var loader = player.moonrise$getChunkLoader();
    return loader != null && ((PaperChunkView.Tickets) (Object) loader).portalix$loadsColumn(column);
  }

  @Override
  public void portalix$forEachEntity(long column, Consumer<Entity> action) {
    var slices = level.moonrise$getEntityLookup().getChunk(ChunkPos.getX(column), ChunkPos.getZ(column));
    if (slices != null) ((PaperEntitySlicesAccessor) (Object) slices).portalix$entities().forEach(action);
  }

  // Moonrise bypasses both vanilla queue entry points. Portal columns still use the
  // connection's batch sender, while the player loader owns the primary view.
  @Inject(method = "markChunkPendingToSend(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/chunk/LevelChunk;)V",
      at = @At("HEAD"), cancellable = true)
  private static void portalix$request(ServerPlayer player, LevelChunk chunk, CallbackInfo ci) {
    ci.cancel();
    var level = ServerLevels.of(player);
    if (level != chunk.getLevel()) return;
    var sender = player.connection.chunkSender;
    var delivery = (ChunkDeliveryAccess) sender;
    delivery.portalix$enterLevel(player);
    long key = ChunkPositions.pack(chunk.getPos());
    if (delivery.portalix$watching(level, key)) return;
    sender.markChunkPendingToSend(chunk);
    if (delivery.portalix$delivered(level, key)) PaperChunkView.watch(player, level, key);
  }

  @Inject(method = "dropChunk", at = @At("HEAD"), cancellable = true)
  private static void portalix$release(ServerPlayer player, ChunkPos pos, CallbackInfo ci) {
    ci.cancel();
    long key = ChunkPositions.pack(pos);
    var level = ServerLevels.of(player);
    if (PlayerPortalVisibility.of(player).contains(key) || PortalServerEvents.retainsTerrain(player, key)
        || level.moonrise$getPlayerChunkLoader().isChunkSent(player, ChunkPositions.x(pos), ChunkPositions.z(pos))) return;
    // A queued unload can still be cancelled. Keep receiving deltas until the client forgets the column.
    player.connection.chunkSender.dropChunk(player, pos);
  }

  @ModifyReturnValue(method = "isChunkTracked", at = @At("RETURN"))
  private boolean portalix$tracked(boolean tracked, ServerPlayer player, int x, int z) {
    if (tracked) return true;
    long key = ChunkPositions.pack(x, z);
    return PlayerPortalVisibility.of(player).contains(key)
        && ((ChunkDeliveryAccess) player.connection.chunkSender).portalix$delivered(level, key);
  }

  @WrapOperation(method = "newTrackerTick", at = @At(value = "INVOKE", target =
      "Lca/spottedleaf/moonrise/patches/entity_tracker/EntityTrackerTrackedEntity;moonrise$tick(Lca/spottedleaf/moonrise/common/misc/NearbyPlayers$TrackedChunk;)V"))
  private void portalix$remoteObservers(EntityTrackerTrackedEntity tracker, TrackedChunk nearby,
      Operation<Void> original) {
    var pos = ((PortalEntityTracking.Tracker) tracker).portalix$trackedEntity().chunkPosition();
    var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(ChunkPositions.pack(pos));
    original.call(tracker, holder == null ? nearby : ((PaperChunkView) holder).portalix$observers(nearby));
  }
}
