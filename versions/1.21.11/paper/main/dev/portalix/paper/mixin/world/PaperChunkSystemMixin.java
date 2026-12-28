package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.paper.util.BaseChunkSystemHooks;
import dev.portalix.paper.world.PaperChunkView;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BaseChunkSystemHooks.class)
abstract class PaperChunkSystemMixin {
  @Inject(method = "onChunkTicking", at = @At("RETURN"))
  private void portalix$columnReady(LevelChunk chunk, ChunkHolder holder, CallbackInfo ci) {
    PaperChunkView.columnReady(chunk);
  }

  @Inject(method = "onChunkNotBorder", at = @At("HEAD"))
  private void portalix$stopUpdates(LevelChunk chunk, ChunkHolder holder, CallbackInfo ci) {
    PaperChunkView.columnUnloaded(chunk);
  }
}
