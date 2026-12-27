package dev.portalix.client.portal;

import dev.portalix.client.particle.ParticleCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;

public record PortalCollector(SubmitNodeCollector target) {
  ParticleCollector surfaces() {
    return new ParticleCollector(target.order(-1));
  }

  ParticleCollector markers() {
    return new ParticleCollector(target.order(Integer.MIN_VALUE));
  }
}
