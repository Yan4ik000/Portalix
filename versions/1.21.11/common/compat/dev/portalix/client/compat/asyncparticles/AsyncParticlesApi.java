package dev.portalix.client.compat.asyncparticles;

import dev.portalix.client.platform.ClientPlatform;
import java.util.Queue;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.jspecify.annotations.Nullable;

final class AsyncParticlesApi {
  static final AsyncParticlesAbi.QueueAccess QUEUES = AsyncParticlesAbi.QueueAccess.REMAPPED_GROUP;

  private AsyncParticlesApi() {}

  static @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
    return ClientPlatform.INSTANCE.gpuParticles(group);
  }
}
