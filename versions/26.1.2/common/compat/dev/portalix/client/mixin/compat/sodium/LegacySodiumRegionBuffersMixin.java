package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumIndexAllocation;
import dev.portalix.client.compat.sodium.SodiumRegionBuffers;
import java.util.stream.Stream;
import net.caffeinemc.mods.sodium.client.gl.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.gl.arena.staging.StagingBuffer;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
abstract class LegacySodiumRegionBuffersMixin implements SodiumRegionBuffers {
  @Shadow @Final private StagingBuffer stagingBuffer;

  @Override
  public PendingUpload portalix$pendingUpload(NativeBuffer data) {
    return new PendingUpload(data);
  }

  @Override
  public SodiumIndexAllocation portalix$allocation(PendingUpload upload) {
    return (SodiumIndexAllocation) (Object) upload.getResult();
  }

  @Override
  public void portalix$upload(CommandList commands, Stream<PendingUpload> uploads) {
    var region = (RenderRegion) (Object) this;
    if (region.getResources().getIndexArena().upload(commands, uploads, region.getFillFractionInv())) region.refreshIndexedTesselation(commands);
  }

  @Override
  public StagingBuffer portalix$staging() {
    return stagingBuffer;
  }
}
