package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.patches.chunk_system.player.RegionizedPlayerChunkLoader.PlayerChunkLoaderData;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.paper.world.PaperChunkView;
import dev.portalix.platform.PortalPlatform;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.server.PortalServerEvents;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkLoaderData.class)
abstract class PaperChunkLoaderMixin implements PaperChunkView.Tickets {
  @Shadow @Final private static byte CHUNK_TICKET_STAGE_GENERATED;
  @Shadow @Final private static byte CHUNK_TICKET_STAGE_TICK;
  @Shadow @Final private Long2ByteOpenHashMap chunkTicketStage;
  @Shadow @Final private ServerPlayer player;
  @Shadow @Final private ServerLevel world;
  @Shadow @Final private LongOpenHashSet sentChunks;
  @Shadow private int lastChunkX;
  @Shadow private int lastChunkZ;
  @Shadow private int lastSendDistance;
  @Shadow private volatile boolean removed;

  @Shadow protected abstract boolean areNeighboursGenerated(int x, int z, int radius);

  @Override
  public boolean portalix$loadsColumn(long column) {
    // Outside simulation distance Moonrise uses FULL tickets for the column and
    // its neighbours instead of one BLOCK_TICKING ticket at the centre.
    byte stage = chunkTicketStage.get(column);
    return (stage == CHUNK_TICKET_STAGE_GENERATED || stage == CHUNK_TICKET_STAGE_TICK)
        && areNeighboursGenerated(ChunkPos.getX(column), ChunkPos.getZ(column), 1);
  }

  @Inject(method = "add", at = @At("HEAD"))
  private void portalix$enterLevel(CallbackInfo ci) {
    ((ChunkDeliveryAccess) player.connection.chunkSender).portalix$enterLevel(player);
  }

  @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE", target =
      "Lca/spottedleaf/moonrise/patches/chunk_system/player/RegionizedPlayerChunkLoader$PlayerChunkLoaderData;getSendViewDistance(IIII)I"))
  private int portalix$trackingDistance(int distance, @Share("clientRadius") LocalIntRef clientRadius) {
    clientRadius.set(distance);
    return PlayerPortalVisibility.of(player).trackingDistance(world.getGameTime(), distance);
  }

  // Moonrise uses the send distance for both its queues and the client cache.
  // Expanding the queues after a crossing must not resize the renderer at every step.
  @ModifyExpressionValue(method = "update", at = @At(value = "FIELD", target =
      "Lca/spottedleaf/moonrise/patches/chunk_system/player/RegionizedPlayerChunkLoader$PlayerChunkLoaderData;lastSentChunkRadius:I"))
  private int portalix$reportedRadius(int radius, @Share("clientRadius") LocalIntRef clientRadius) {
    if (radius != clientRadius.get()) return Integer.MIN_VALUE;
    return PlayerPortalVisibility.of(player).trackingDistance(world.getGameTime(), radius);
  }

  @ModifyArg(method = "update", at = @At(value = "INVOKE", target =
      "Lca/spottedleaf/moonrise/patches/chunk_system/player/RegionizedPlayerChunkLoader$PlayerChunkLoaderData;updateClientChunkRadius(I)Lnet/minecraft/network/protocol/Packet;"))
  private int portalix$clientRadius(int distance, @Share("clientRadius") LocalIntRef clientRadius) {
    return clientRadius.get();
  }

  @Inject(method = "update", at = @At(value = "INVOKE", ordinal = 0, target =
      "Lca/spottedleaf/moonrise/common/misc/SingleUserAreaMap;update(III)Z"))
  private void portalix$beginMove(CallbackInfo ci, @Share("moving") LocalBooleanRef moving) {
    if (lastSendDistance == Integer.MIN_VALUE) return;
    moving.set(true);
    PortalServerEvents.observerMoved(player, lastSendDistance);
  }

  @Inject(method = "update", at = @At("RETURN"))
  private void portalix$endMove(CallbackInfo ci, @Share("moving") LocalBooleanRef moving) {
    if (!moving.get() && player.getChunkTrackingView() != ChunkTrackingView.EMPTY) return;
    // Paper leaves the vanilla view empty. Publish the exact center and radius
    // used by Moonrise so the portal tracker can distinguish shared columns.
    player.setChunkTrackingView(ChunkTrackingView.of(new ChunkPos(lastChunkX, lastChunkZ), lastSendDistance));
    if (moving.get()) PortalServerEvents.observerMoveFinished(player);
  }

  @WrapOperation(method = "update", at = @At(value = "INVOKE", target =
      "Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;contains(J)Z"))
  private boolean portalix$adoptColumn(LongOpenHashSet sent, long key, Operation<Boolean> original) {
    if (original.call(sent, key)) return true;
    // The player can leave this area again before Moonrise's send queue reaches
    // a column already delivered through the portal. Own its unload immediately.
    if (!((ChunkDeliveryAccess) player.connection.chunkSender).portalix$retain(player, key)) return false;
    sent.add(key);
    return true;
  }

  @ModifyReturnValue(method = "wantChunkSent(II)Z", at = @At("RETURN"))
  private boolean portalix$needsDelivery(boolean wanted, int x, int z) {
    if (!wanted) return false;
    // Completing generation enqueues even adopted columns. By sendChunk the queue
    // has already waited for their neighbours and charged the player's send budget.
    long key = ChunkPositions.pack(x, z);
    return !sentChunks.contains(key)
        || !((ChunkDeliveryAccess) player.connection.chunkSender).portalix$delivered(world, key);
  }

  @Inject(method = "sendChunk", at = @At("HEAD"), cancellable = true)
  private void portalix$promote(int x, int z, CallbackInfo ci) {
    long key = ChunkPositions.pack(x, z);
    var delivery = (ChunkDeliveryAccess) player.connection.chunkSender;
    // Moonrise owns sentChunks. The holder already has the watcher for a portal
    // column, so promotion must not register the same player twice.
    if (delivery.portalix$retain(player, key)) {
      PaperChunkView.watch(player, world, key);
      sentChunks.add(key);
      ci.cancel();
    } else if (delivery.portalix$presentColumns(world).contains(key)) {
      sentChunks.remove(key);
      PaperChunkView.unwatch(player, world, key);
    }
  }

  @Inject(method = "sendUnloadChunkRaw", at = @At("HEAD"), cancellable = true)
  private void portalix$demote(int x, int z, CallbackInfo ci) {
    long key = ChunkPositions.pack(x, z);
    if (!removed && (PlayerPortalVisibility.of(player).contains(key)
        || PortalServerEvents.retainsTerrain(player, key))) ci.cancel();
  }

  @Inject(method = "sendUnloadChunkRaw", at = @At("RETURN"))
  private void portalix$forgotten(int x, int z, CallbackInfo ci) {
    ((ChunkDeliveryAccess) player.connection.chunkSender).portalix$forgetColumn(player, ChunkPositions.pack(x, z));
  }

  @Inject(method = "remove", at = @At("RETURN"))
  private void portalix$leaveLevel(CallbackInfo ci) {
    var delivery = (ChunkDeliveryAccess) player.connection.chunkSender;
    long[] remaining = delivery.portalix$presentColumns(world).toLongArray();
    delivery.portalix$leaveLevel(player);
    for (long key : remaining) PortalPlatform.INSTANCE.forgetChunk(player, world, ChunkPositions.unpack(key));
  }
}
