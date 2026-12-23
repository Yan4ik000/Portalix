package dev.portalix.client.compat.asyncparticles;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;

public final class AsyncParticlesApi {
  static final AsyncParticlesAbi.QueueAccess QUEUES = AsyncParticlesAbi.QueueAccess.ENGINE;
  private static Map<ParticleRenderType, Queue<TextureSheetParticle>> particles = Map.of();

  private AsyncParticlesApi() {}

  public static void register(Map<ParticleRenderType, Queue<TextureSheetParticle>> gpuParticles) {
    particles = gpuParticles;
  }

  public static Object withGpuParticles(Object cpu, Object type) {
    var gpu = particles.get(type);
    if (gpu == null || gpu.isEmpty()) return cpu;
    if (cpu == null) return gpu;
    @SuppressWarnings("unchecked")
    var queue = (Queue<Particle>) cpu;
    if (queue.isEmpty()) return gpu;
    // The primary renderer still owns both queues, including their tick and removal semantics.
    var merged = new ArrayDeque<Particle>(queue.size() + gpu.size());
    merged.addAll(queue);
    merged.addAll(gpu);
    return merged;
  }
}
