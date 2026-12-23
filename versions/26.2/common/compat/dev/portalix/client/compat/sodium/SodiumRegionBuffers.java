package dev.portalix.client.compat.sodium;

import java.util.stream.Stream;
import net.caffeinemc.mods.sodium.client.gpu.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;

public interface SodiumRegionBuffers {
  PendingUpload portalix$pendingUpload(NativeBuffer data);
  SodiumIndexAllocation portalix$allocation(PendingUpload upload);
  void portalix$upload(Stream<PendingUpload> uploads);

  default void portalix$releaseBuffers(Runnable release) {
    release.run();
  }
}
