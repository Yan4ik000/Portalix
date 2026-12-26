package dev.portalix.client.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.ClientNetworking;
import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.client.world.PortalChunkStorageAccess;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.network.portal.PortalViewSettingsPayload;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientChunkCache.class)
abstract class PortalChunkCacheMixin implements MinecraftPortalChunks.Access {
  @Shadow @Final private ClientLevel level;
  @Shadow private volatile ClientChunkCache.Storage storage;

  @Unique private MinecraftPortalChunks portalix$chunks;

  @Inject(method = "<init>", at = @At("TAIL"))
  private void portalix$terrainIndex(CallbackInfo ci) {
    portalix$chunks = new MinecraftPortalChunks(level);
  }

  @Override
  public MinecraftPortalChunks portalix$chunks() {
    return portalix$chunks;
  }

  @ModifyExpressionValue(
      method = "replaceWithPacketData",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;inRange(II)Z"))
  private boolean portalix$acceptRemoteColumn(boolean inRange) {
    // The server can send the exit column before its portal state reaches the client.
    return inRange || ClientNetworking.canServerReceive(PortalViewSettingsPayload.TYPE);
  }

  @WrapOperation(
      method = {"replaceBiomes", "drop"},
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;inRange(II)Z"),
      require = 2, allow = 2)
  private boolean portalix$retainedRange(ClientChunkCache.Storage current, int x, int z,
      Operation<Boolean> original) {
    if (original.call(current, x, z)) return true;
    return portalix$chunks.lookup((PortalChunkStorageAccess) (Object) current, x, z) != null;
  }

  @WrapOperation(
      method = {"replaceWithPacketData", "replaceBiomes"},
      at = @At(value = "INVOKE",
          target = "Ljava/util/concurrent/atomic/AtomicReferenceArray;get(I)Ljava/lang/Object;"),
      require = 2, allow = 2)
  private Object portalix$packetLookup(AtomicReferenceArray<LevelChunk> slots, int index,
      Operation<Object> original, @Local(argsOnly = true, ordinal = 0) int x,
      @Local(argsOnly = true, ordinal = 1) int z) {
    return portalix$chunks.find((LevelChunk) original.call(slots, index), x, z);
  }

  @WrapOperation(
      method = "drop",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;getChunk(I)Lnet/minecraft/world/level/chunk/LevelChunk;"),
      require = 1, allow = 1)
  private LevelChunk portalix$forgetLookup(ClientChunkCache.Storage storage, int index,
      Operation<LevelChunk> original, ChunkPos pos) {
    return portalix$chunks.find(original.call(storage, index), ChunkPositions.x(pos), ChunkPositions.z(pos));
  }

  @Inject(method = "replaceWithPacketData",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/multiplayer/ClientLevel;onChunkLoaded(Lnet/minecraft/world/level/ChunkPos;)V"),
      require = 1, allow = 1)
  private void portalix$indexColumn(CallbackInfoReturnable<LevelChunk> ci, @Local LevelChunk chunk) {
    portalix$chunks.updateColumn(chunk);
  }

  @WrapOperation(
      method = "updateViewRadius",
      at = @At(value = "INVOKE",
          target = "Ljava/util/concurrent/atomic/AtomicReferenceArray;get(I)Ljava/lang/Object;"),
      require = 1, allow = 1)
  private Object portalix$keepOutsideRadius(AtomicReferenceArray<LevelChunk> slots, int index,
      Operation<Object> original, @Local(ordinal = 0) ClientChunkCache.Storage resized) {
    var chunk = (LevelChunk) original.call(slots, index);
    if (chunk != null) {
      var pos = chunk.getPos();
      if (!((PortalChunkStorageAccess) (Object) resized).portalix$inRange(ChunkPositions.x(pos), ChunkPositions.z(pos))) {
        if (portalix$chunks.hasRemoteView()) portalix$chunks.retain(chunk);
        else portalix$chunks.removed(pos);
        return null;
      }
    }
    return chunk;
  }

  @WrapOperation(
      method = "updateViewRadius",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;replace(ILnet/minecraft/world/level/chunk/LevelChunk;)V"),
      require = 1, allow = 1)
  private void portalix$transferSlot(ClientChunkCache.Storage resized, int index, LevelChunk chunk,
      Operation<Void> original) {
    if (portalix$chunks.hasRemoteView()) {
      // Retained columns already belong to this view's tracking sets.
      ((PortalChunkStorageAccess) (Object) resized).portalix$slots().set(index, chunk);
    } else {
      original.call(resized, index, chunk);
    }
  }

  @WrapOperation(
      method = "updateViewRadius",
      at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
          target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;storage:Lnet/minecraft/client/multiplayer/ClientChunkCache$Storage;"),
      require = 1, allow = 1)
  private void portalix$publishResize(ClientChunkCache cache, ClientChunkCache.Storage resized,
      Operation<Void> original) {
    if (portalix$chunks.hasRemoteView())
      ((PortalChunkStorageAccess) (Object) resized).portalix$inheritTracking((PortalChunkStorageAccess) (Object) storage);
    original.call(cache, resized);
  }
}
