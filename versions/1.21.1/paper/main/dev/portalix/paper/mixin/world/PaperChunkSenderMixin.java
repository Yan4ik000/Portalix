package dev.portalix.paper.mixin.world;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.paper.world.PaperChunkView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class PaperChunkSenderMixin {
  @Inject(method = "dropChunk", at = @At("TAIL"))
  private void portalix$unwatch(ServerPlayer player, ChunkPos pos, CallbackInfo ci) {
    PaperChunkView.unwatch(player, ServerLevels.of(player), ChunkPositions.pack(pos));
  }

  @Inject(method = "sendChunk", at = @At("HEAD"))
  private static void portalix$watch(ServerGamePacketListenerImpl connection, ServerLevel level, LevelChunk chunk,
      CallbackInfo ci) {
    var player = connection.player;
    var pos = chunk.getPos();
    long key = ChunkPositions.pack(pos);
    PaperChunkView.watch(player, level, key);
    // A portal batch may win the race with a pending primary send.
    var loader = player.moonrise$getChunkLoader();
    if (loader != null && player.getChunkTrackingView().contains(pos))
      loader.getSentChunksRaw().add(key);
  }
}
