package dev.portalix.client.compat.sodium;

import java.util.stream.Stream;
import net.caffeinemc.mods.sodium.client.gl.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.gl.arena.staging.StagingBuffer;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;

public interface SodiumRegionBuffers {
  PendingUpload portalix$pendingUpload(NativeBuffer data);
  SodiumIndexAllocation portalix$allocation(PendingUpload upload);
  void portalix$upload(CommandList commands, Stream<PendingUpload> uploads);
  StagingBuffer portalix$staging();

  default void portalix$releaseBuffers(Runnable release) {
    release.run();
  }
}
