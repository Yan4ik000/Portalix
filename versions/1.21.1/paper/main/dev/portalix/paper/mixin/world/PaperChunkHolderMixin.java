package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.common.list.ReferenceList;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers.TrackedChunk;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.paper.world.PaperChunkView;
import dev.portalix.paper.world.PaperEntityObservers;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.server.PortalServerEvents;
import java.util.List;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkHolder.class)
abstract class PaperChunkHolderMixin implements PaperChunkView {
  @Shadow @Final private ReferenceList<ServerPlayer> playersSentChunkTo;
  @Unique private @Nullable TrackedChunk portalix$observers;

  @Inject(method = {"moonrise$addReceivedChunk", "moonrise$removeReceivedChunk"}, at = @At("RETURN"))
  private void portalix$watchersChanged(ServerPlayer player, CallbackInfo ci) {
    portalix$observers = null;
  }

  @Override
  public @Nullable TrackedChunk portalix$observers(@Nullable TrackedChunk nearby) {
    if (portalix$observers != null) return portalix$observers;
    var type = NearbyPlayers.NearbyMapType.VIEW_DISTANCE;
    var primary = nearby == null ? null : nearby.getPlayers(type);
    var players = playersSentChunkTo.getRawDataUnchecked();
    for (int i = 0; i < playersSentChunkTo.size(); i++) {
      if (primary != null && primary.contains(players[i])) continue;
      // Use the actual recipients only for entity tracking. Mutating NearbyPlayers
      // itself would also change mob spawning, ticking and other proximity queries.
      return portalix$observers = PaperEntityObservers.of((ChunkHolder) (Object) this, playersSentChunkTo);
    }
    return nearby;
  }

  @ModifyReturnValue(method = "moonrise$getPlayers", at = @At("RETURN"))
  private List<ServerPlayer> portalix$lightRecipients(List<ServerPlayer> recipients, boolean boundaryOnly) {
    if (!boundaryOnly) return recipients;
    var holder = (ChunkHolder) (Object) this;
    long key = ChunkPositions.pack(holder.getPos());
    var loader = ((ChunkMap) holder.playerProvider).level.moonrise$getPlayerChunkLoader();
    var players = playersSentChunkTo.getRawDataUnchecked();
    for (int i = 0; i < playersSentChunkTo.size(); i++) {
      var player = players[i];
      if (recipients.contains(player)) continue;
      // Portal-only recipients also need light changes during a cancellable unload.
      if (PlayerPortalVisibility.of(player).contains(key) || PortalServerEvents.retainsTerrain(player, key)
          || !loader.isChunkSent(player, ChunkPositions.x(holder.getPos()), ChunkPositions.z(holder.getPos())))
        recipients.add(player);
    }
    return recipients;
  }
}
