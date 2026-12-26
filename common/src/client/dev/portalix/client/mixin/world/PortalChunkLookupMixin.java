package dev.portalix.client.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.client.world.PortalChunkStorageAccess;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientChunkCache.class)
abstract class PortalChunkLookupMixin implements MinecraftPortalChunks.Access {
  @Shadow @Final private LevelChunk emptyChunk;
  @Shadow private volatile ClientChunkCache.Storage storage;

  @WrapOperation(
      method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;getChunk(I)Lnet/minecraft/world/level/chunk/LevelChunk;"))
  private @Nullable LevelChunk portalix$readSlot(ClientChunkCache.Storage ring, int index,
      Operation<LevelChunk> original, @Local(argsOnly = true, ordinal = 0) int x,
      @Local(argsOnly = true, ordinal = 1) int z) {
    // Java loads the receiver before evaluating storage.getIndex(x, z). A resize on
    // the client thread can make that index belong to a newer ring on a mesh worker.
    if (ring != storage) index = ((PortalChunkStorageAccess) (Object) ring).portalix$index(x, z);
    return original.call(ring, index);
  }

  @ModifyReturnValue(
      method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;",
      at = @At("RETURN"))
  private @Nullable LevelChunk portalix$retainedColumn(@Nullable LevelChunk result, int x, int z) {
    if (result != null && result != emptyChunk) return result;
    // A center change can precede the server's drop packet even after the last portal closes.
    var retained = portalix$chunks().lookup((PortalChunkStorageAccess) (Object) storage, x, z);
    return retained != null ? retained : result;
  }
}
