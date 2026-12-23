package dev.portalix.neoforge.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.compat.minecraft.ChunkPositions;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

// Lithium replaces getChunk at the default priority. Its cache stores only non-null
// chunks, leaving just getChunkNow with the vanilla cached-miss path.
@Mixin(value = ServerChunkCache.class, priority = 1100)
abstract class PortalChunkLoadingLookupMixin {
  @Shadow
  private ChunkHolder getVisibleChunkIfPresent(long position) {
    throw new AssertionError();
  }

  @Definition(id = "cache", field = "Lnet/minecraft/server/level/ServerChunkCache;lastChunk:[Lnet/minecraft/world/level/chunk/ChunkAccess;")
  @Expression("this.cache[?]")
  @ModifyExpressionValue(method = {"getChunk", "getChunkNow"}, at = @At("MIXINEXTRAS:EXPRESSION"),
      require = 1, allow = 2)
  private ChunkAccess portalix$constructedAfterCachedMiss(ChunkAccess cached, int x, int z) {
    if (cached != null) return cached;
    // A cached miss would otherwise return before NeoForge's currentlyLoading lookup.
    var holder = getVisibleChunkIfPresent(ChunkPositions.pack(x, z));
    return holder == null ? null : holder.currentlyLoading;
  }
}
