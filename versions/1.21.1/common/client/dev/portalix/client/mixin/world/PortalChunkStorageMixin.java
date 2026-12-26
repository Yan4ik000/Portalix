package dev.portalix.client.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.client.world.PortalChunkStorageAccess;
import dev.portalix.compat.minecraft.ChunkPositions;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.Storage.class)
abstract class PortalChunkStorageMixin implements PortalChunkStorageAccess {
  @Shadow private int chunkCount;
  @Unique private ClientChunkCache portalix$owner;

  @Inject(method = "<init>", at = @At("TAIL"))
  private void portalix$bindOwner(ClientChunkCache owner, int radius, CallbackInfo ci) {
    portalix$owner = owner;
  }

  @Override
  @Invoker("inRange")
  public abstract boolean portalix$inRange(int x, int z);

  @Override
  @Invoker("getIndex")
  public abstract int portalix$index(int x, int z);

  @Override
  @Accessor("chunks")
  public abstract AtomicReferenceArray<LevelChunk> portalix$slots();

  @Override
  public void portalix$inheritTracking(PortalChunkStorageAccess previous) {
    var old = (PortalChunkStorageMixin) previous;
    chunkCount = old.chunkCount;
  }

  @WrapOperation(
      method = "replace(ILnet/minecraft/world/level/chunk/LevelChunk;)V",
      at = @At(value = "INVOKE",
          target = "Ljava/util/concurrent/atomic/AtomicReferenceArray;getAndSet(ILjava/lang/Object;)Ljava/lang/Object;"),
      require = 1, allow = 1)
  private Object portalix$place(AtomicReferenceArray<LevelChunk> slots, int index,
      Object value, Operation<Object> original) {
    var chunk = (LevelChunk) value;
    if (chunk == null) return original.call(slots, index, value);
    var chunks = portalix$chunks();
    var pos = chunk.getPos();
    chunks.added(pos);
    if (portalix$inRange(ChunkPositions.x(pos), ChunkPositions.z(pos))) {
      var displaced = slots.get(index);
      // A ring slot can still hold a delivered chunk from the previous center.
      if (displaced != null) {
        if (!chunks.hasRemoteView()) {
          chunks.removed(displaced.getPos());
          return original.call(slots, index, chunk);
        }
        chunks.retain(displaced);
      }
      original.call(slots, index, chunk);
    } else {
      chunks.retain(chunk);
    }
    return null;
  }

  @WrapOperation(
      method = "replace(ILnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)Lnet/minecraft/world/level/chunk/LevelChunk;",
      at = @At(value = "INVOKE",
          target = "Ljava/util/concurrent/atomic/AtomicReferenceArray;compareAndSet(ILjava/lang/Object;Ljava/lang/Object;)Z"),
      require = 1, allow = 1)
  private boolean portalix$remove(AtomicReferenceArray<LevelChunk> slots, int index,
      Object old, Object replacement, Operation<Boolean> original) {
    boolean removed = slots.get(index) == old ? original.call(slots, index, old, replacement)
        : portalix$chunks().forget((LevelChunk) old);
    if (removed) portalix$chunks().removed(((LevelChunk) old).getPos());
    return removed;
  }

  @Unique
  private MinecraftPortalChunks portalix$chunks() {
    return ((MinecraftPortalChunks.Access) portalix$owner).portalix$chunks();
  }
}
