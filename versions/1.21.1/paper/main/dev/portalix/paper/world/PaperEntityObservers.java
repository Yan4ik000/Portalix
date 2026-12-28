package dev.portalix.paper.world;

import ca.spottedleaf.moonrise.common.list.ReferenceList;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers.TrackedChunk;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;

public final class PaperEntityObservers {
  private PaperEntityObservers() {}

  public static TrackedChunk of(ChunkHolder holder, ReferenceList<ServerPlayer> recipients) {
    var observers = new TrackedChunk();
    var players = recipients.getRawDataUnchecked();
    for (int i = 0; i < recipients.size(); i++)
      observers.addPlayer(players[i], NearbyPlayers.NearbyMapType.VIEW_DISTANCE);
    return observers;
  }
}
