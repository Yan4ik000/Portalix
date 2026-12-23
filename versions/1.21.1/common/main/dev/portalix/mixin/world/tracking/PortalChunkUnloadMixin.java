package dev.portalix.mixin.world.tracking;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class PortalChunkUnloadMixin {
  @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

  @Inject(method = "scheduleUnload", at = @At("HEAD"), cancellable = true)
  private void portalix$skipReclaimedHolder(long position, ChunkHolder holder, CallbackInfo ci) {
    // A view change can reclaim the holder while its save callback is queued. In 1.21.1
    // that callback reschedules before checking ownership. Draining the queue on shutdown
    // then spins on a completed save future while generation needs a server tick.
    if (pendingUnloads.get(position) != holder) ci.cancel();
  }
}
