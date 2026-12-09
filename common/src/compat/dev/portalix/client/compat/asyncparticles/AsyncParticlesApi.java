package dev.portalix.client.compat.asyncparticles;

import fun.qu_an.minecraft.asyncparticles.client.addon.GpuParticleGroup;
import fun.qu_an.minecraft.asyncparticles.client.config.ConfigHelper;
import java.util.Queue;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.jspecify.annotations.Nullable;

final class AsyncParticlesApi {
  static final String CLIENT_PACKAGE = "fun/qu_an/minecraft/asyncparticles/client/";
  static final boolean REQUIRE_QUEUE_SIGNATURE = true;

  private AsyncParticlesApi() {}

  static @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
    return ConfigHelper.isGpuParticles() && group instanceof GpuParticleGroup gpuGroup
        ? gpuGroup.asyncparticles$getGpuParticles() : null;
  }
}
