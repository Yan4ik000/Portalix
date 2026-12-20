package dev.portalix.fabric.mixin;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.fabric.ChunkInitializationScope;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
abstract class PortalChunkLoadingLookupMixin implements ChunkInitializationScope {
  @Shadow @Final private ServerLevel level;

  // Only the owning server thread can observe post-load chunks. Keep nested
  // initializations on this level's cache instead of probing a ThreadLocal on every read.
  @Unique private final List<LevelChunk> portalix$loading = new ArrayList<>();

  @Override
  public void portalix$withInitializingChunk(LevelChunk chunk, Runnable action) {
    portalix$loading.add(chunk);
    try {
      action.run();
    } finally {
      portalix$loading.removeLast();
    }
  }

  @Unique
  private @Nullable LevelChunk portalix$findInitializingChunk(int x, int z) {
    if (!level.getServer().isSameThread()) return null;
    for (int i = portalix$loading.size() - 1; i >= 0; i--) {
      var chunk = portalix$loading.get(i);
      var pos = chunk.getPos();
      if (ChunkPositions.x(pos) == x && ChunkPositions.z(pos) == z) return chunk;
    }
    return null;
  }

  @Inject(method = "getChunk", at = @At("HEAD"), cancellable = true)
  private void portalix$initializingChunk(int x, int z, ChunkStatus status, boolean load,
      CallbackInfoReturnable<ChunkAccess> cir) {
    var chunk = portalix$findInitializingChunk(x, z);
    if (chunk != null) cir.setReturnValue(chunk);
  }

  @Inject(method = "getChunkNow", at = @At("HEAD"), cancellable = true)
  private void portalix$initializingChunkNow(int x, int z, CallbackInfoReturnable<LevelChunk> cir) {
    var chunk = portalix$findInitializingChunk(x, z);
    if (chunk != null) cir.setReturnValue(chunk);
  }
}
