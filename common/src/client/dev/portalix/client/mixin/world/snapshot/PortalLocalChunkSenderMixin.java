package dev.portalix.client.mixin.world.snapshot;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.client.world.snapshot.LocalChunkPalettes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerChunkSender.class)
abstract class PortalLocalChunkSenderMixin {
  @Shadow @Final private boolean memoryConnection;

  @WrapOperation(
      method = "sendNextChunks",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/server/network/PlayerChunkSender;sendChunk(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
  private void portalix$sendColumn(ServerGamePacketListenerImpl connection, ServerLevel level,
      LevelChunk chunk, Operation<Void> original) {
    var player = connection.player;
    if (memoryConnection && !player.getChunkTrackingView().contains(chunk.getPos())
        && PlayerPortalVisibility.of(player).contains(ChunkPositions.pack(chunk.getPos()))) {
      LocalChunkPalettes.send(() -> original.call(connection, level, chunk));
    } else {
      original.call(connection, level, chunk);
    }
  }
}
