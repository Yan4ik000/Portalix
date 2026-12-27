package dev.portalix.client.portal;

import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.render.PortalRenderQueue;

public record PortalCollector(PortalRenderQueue target) {
  ParticleCollector surfaces() {
    return new ParticleCollector(target);
  }

  ParticleCollector markers() {
    return new ParticleCollector(target);
  }
}
