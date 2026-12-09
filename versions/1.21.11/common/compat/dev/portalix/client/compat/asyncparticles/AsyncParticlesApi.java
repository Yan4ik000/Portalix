package dev.portalix.client.compat.asyncparticles;

import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.platform.ModPresence;
import java.util.Queue;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.jspecify.annotations.Nullable;

final class AsyncParticlesApi {
  static final String CLIENT_PACKAGE =
      ModPresence.INSTANCE.loaderId() + "/fun/qu_an/minecraft/asyncparticles/client/";
  static final boolean REQUIRE_QUEUE_SIGNATURE = false;

  private AsyncParticlesApi() {}

  static @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
    return ClientPlatform.INSTANCE.gpuParticles(group);
  }
}
