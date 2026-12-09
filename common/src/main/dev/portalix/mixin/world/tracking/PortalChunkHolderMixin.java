package dev.portalix.mixin.world.tracking;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.server.PortalServerEvents;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkHolder.class)
abstract class PortalChunkHolderMixin {
  @Shadow private int oldTicketLevel;

  @WrapOperation(method = "broadcastChanges", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/server/level/ChunkHolder$PlayerProvider;getPlayers(Lnet/minecraft/world/level/ChunkPos;Z)Ljava/util/List;",
      ordinal = 0), require = 1, allow = 1)
  private List<ServerPlayer> portalix$lightRecipients(ChunkHolder.PlayerProvider provider, ChunkPos pos,
      boolean boundaryOnly, Operation<List<ServerPlayer>> original, @Local(argsOnly = true) LevelChunk chunk) {
    var boundary = original.call(provider, pos, boundaryOnly);
    List<ServerPlayer> recipients = boundary;
    var level = (ServerLevel) chunk.getLevel();
    long column = ChunkPositions.pack(pos);
    // A portal chunk can be delivered before server light propagation finishes, even off the tracking border.
    for (var player : level.players()) {
      if (!PlayerPortalVisibility.of(player).contains(column) && !PortalServerEvents.retainsTerrain(player, column))
        continue;
      var delivery = (ChunkDeliveryAccess) player.connection.chunkSender;
      if (!delivery.portalix$delivered(level, column) || boundary.contains(player)) continue;
      if (recipients == boundary) recipients = new ArrayList<>(boundary);
      recipients.add(player);
    }
    return recipients;
  }

  @Inject(method = "demoteFullChunk", at = @At("HEAD"), require = 1, allow = 1)
  private void portalix$stopCollectingUpdates(ChunkMap map, FullChunkStatus status, CallbackInfo ci) {
    if (status.isOrAfter(FullChunkStatus.BLOCK_TICKING)
        || !ChunkLevel.fullStatus(oldTicketLevel).isOrAfter(FullChunkStatus.BLOCK_TICKING)) return;
    var level = ((ChunkMapAccessor) map).portalix$level();
    long column = ChunkPositions.pack(((ChunkHolder) (Object) this).getPos());
    for (var player : level.players())
      ((ChunkDeliveryAccess) player.connection.chunkSender).portalix$invalidate(player, column);
  }
}
