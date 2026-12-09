package dev.portalix.test.client;

import neoforge.fun.qu_an.minecraft.asyncparticles.client.addon.GpuParticleGroup;
import neoforge.fun.qu_an.minecraft.asyncparticles.client.config.ConfigHelper;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;

final class AsyncParticleTestAccess {
  private AsyncParticleTestAccess() {}

  static boolean gpuEnabled() {
    return ConfigHelper.isGpuParticles();
  }

  static Collection<? extends Particle> queue(ParticleGroup<?> group) {
    return group instanceof GpuParticleGroup gpuGroup ? gpuGroup.asyncparticles$getGpuParticles() : List.of();
  }
}
