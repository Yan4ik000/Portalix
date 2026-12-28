package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.common.list.ReferenceList;
import ca.spottedleaf.moonrise.common.misc.NearbyPlayers.TrackedChunk;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TrackedChunk.class)
public interface PaperTrackedChunkAccessor {
  @Accessor("players")
  ReferenceList<ServerPlayer>[] portalix$players();

  @Accessor("nonEmptyLists")
  void portalix$nonEmptyLists(int size);
}
