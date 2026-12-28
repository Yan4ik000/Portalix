package dev.portalix.paper.world;

import ca.spottedleaf.moonrise.common.list.ReferenceList;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers.TrackedChunk;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.paper.mixin.world.PaperTrackedChunkAccessor;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;

public final class PaperEntityObservers {
  private PaperEntityObservers() {}

  public static TrackedChunk of(ChunkHolder holder, ReferenceList<ServerPlayer> recipients) {
    var nearby = ((ChunkMap) holder.playerProvider).level.moonrise$getNearbyPlayers();
    var observers = new TrackedChunk(ChunkPositions.pack(holder.getPos()), nearby);
    // TrackedChunk.addPlayer publishes the new list in the world's proximity index.
    // Bind only the entity tracker's view, which expires when recipients change.
    var access = (PaperTrackedChunkAccessor) (Object) observers;
    access.portalix$players()[NearbyPlayers.NearbyMapType.VIEW_DISTANCE.ordinal()] = recipients;
    access.portalix$nonEmptyLists(1);
    return observers;
  }
}
