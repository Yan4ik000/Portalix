package dev.portalix.client.compat.asyncparticles;

import dev.portalix.platform.ModPresence;
import java.util.Queue;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.jspecify.annotations.Nullable;

public final class AsyncParticlesCompatibility {
  public static final String BEGIN_FRAME = AsyncParticlesAbi.BEGIN_FRAME;
  public static final String COMPUTE = AsyncParticlesAbi.COMPUTE;
  public static final String ENSURE_COMPUTE_READY =
      "ensureComputeReady()L" + AsyncParticlesAbi.CLIENT + AsyncParticlesAbi.RESULT + ";";

  private static final AsyncParticlesAbi ABI = AsyncParticlesAbi.forLoader(ModPresence.INSTANCE.loaderId());
  private static final boolean SUPPORTED = ABI.checkInstalledMod();

  private AsyncParticlesCompatibility() {}

  public static boolean isSupported() {
    return SUPPORTED;
  }

  public static boolean supportsTarget(String className) {
    return ABI.supportsTarget(className);
  }

  public static @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
    return AsyncParticlesApi.gpuParticles(group);
  }
}
