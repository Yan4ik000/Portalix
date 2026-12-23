package dev.portalix.client.compat.asyncparticles;

import dev.portalix.platform.ModPresence;

public final class AsyncParticlesCompatibility {
  public static final String BEGIN_FRAME = AsyncParticlesAbi.BEGIN_FRAME;
  private static final AsyncParticlesAbi ABI = AsyncParticlesAbi.forLoader(ModPresence.INSTANCE.loaderId());
  private static final boolean SUPPORTED = ABI.checkInstalledMod();

  private AsyncParticlesCompatibility() {}

  public static boolean isSupported() {
    return SUPPORTED;
  }

  public static boolean supportsTarget(String className) {
    return ABI.supportsTarget(className);
  }
}
