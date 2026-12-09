package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumIndexAllocation;
import dev.portalix.client.compat.sodium.SodiumRegionBuffers;
import java.util.stream.Stream;
import net.caffeinemc.mods.sodium.client.gpu.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
abstract class LegacySodiumRegionBuffersMixin implements SodiumRegionBuffers {
  @Override
  public PendingUpload portalix$pendingUpload(NativeBuffer data) {
    return new PendingUpload(data);
  }

  @Override
  public SodiumIndexAllocation portalix$allocation(PendingUpload upload) {
    return (SodiumIndexAllocation) (Object) upload.getResult();
  }

  @Override
  public void portalix$upload(Stream<PendingUpload> uploads) {
    var region = (RenderRegion) (Object) this;
    if (region.getResources().getIndexArena().upload(uploads, region.getFillFractionInv())) region.onIndexBufferResized();
  }
}
