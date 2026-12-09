package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.client.compat.asyncparticles.AsyncParticlesCompatibility;
import dev.portalix.test.client.mixin.ParticleEngineAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class AsyncParticleObservation {
  private final Minecraft client;
  private final boolean gpu;
  private final List<Particle> primary = new ArrayList<>();
  private FrameCapture.Region region;
  private int baseline;
  private int visible;

  AsyncParticleObservation(Minecraft client, boolean gpu) {
    this.client = client;
    this.gpu = gpu;
    check(AsyncParticlesCompatibility.isSupported(), "AsyncParticles is missing from the selected test");
    check(AsyncParticleTestAccess.gpuEnabled() == gpu, "AsyncParticles did not activate the selected GPU mode");
  }

  String sceneId() {
    return gpu ? "async_particles_gpu" : "async_particles_cpu";
  }

  void placePrimary(FrameCapture.Frame frame, Vec3 right) {
    var center = frame.cameraPosition().add(client.player.getLookAngle().scale(1.6)).add(right.scale(.95));
    region = frame.project(new AABB(center, center).inflate(.35)).orElseThrow();
    baseline = primaryPixels(frame);
    for (int x = -1; x <= 1; x++) {
      var position = center.add(right.scale(x * .08));
      var particle = client.particleEngine.createParticle(new DustParticleOptions(0xff00ff, 1),
          position.x, position.y, position.z, 0, 0, 0);
      check(particle != null, "Primary camera dust was rejected");
      particle.setParticleSpeed(0, 0, 0);
      particle.setLifetime(80);
      primary.add(particle);
    }
  }

  Map<String, Object> verify(FrameCapture.Frame frame, List<Particle> remote) {
    var groups = ((ParticleEngineAccessor) client.particleEngine).portalix$particleGroups().values();
    int primaryGpu = 0;
    int remoteGpu = 0;
    for (var group : groups) {
      var queue = AsyncParticleTestAccess.queue(group);
      for (var particle : primary) if (queue.contains(particle)) primaryGpu++;
      for (var particle : remote) if (queue.contains(particle)) remoteGpu++;
    }
    check(primaryGpu == (gpu ? primary.size() : 0) && remoteGpu == (gpu ? remote.size() : 0),
        "Authored particles did not follow the selected AsyncParticles queue: primary=" + primaryGpu + ", remote=" + remoteGpu);
    visible = primaryPixels(frame);
    check(visible >= baseline + 12, "Primary camera particles disappeared while rendering the portal");
    return Map.of("gpu", gpu, "primaryGpuParticles", primaryGpu, "remoteGpuParticles", remoteGpu,
        "primaryPixelsBefore", baseline, "primaryPixelsDuring", visible);
  }

  void remove() {
    primary.forEach(Particle::remove);
  }

  void verifyRemoval(FrameCapture.Frame frame) {
    check(primaryPixels(frame) <= baseline + (visible - baseline) * .1,
        "Removed primary particles remained in the AsyncParticles frame");
  }

  private int primaryPixels(FrameCapture.Frame frame) {
    return PortalSceneAssertions.pixels(frame, region, FrameCapture.Material.MAGENTA).matched();
  }
}
