package dev.portalix.client.particle;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.ParticleRenderTypes;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.client.render.PortalRenderQueue.CustomGeometryRenderer;
import dev.portalix.client.render.ShotParticleMaterial;

public record ParticleCollector(PortalRenderQueue target) {
  interface Geometry extends CustomGeometryRenderer {}

  record Layer(ParticleRenderTypes.Material type) {
    static Layer sprite(ParticleMaterialLibrary.Material material) {
      return new Layer(ParticleRenderTypes.spritecard(material.texture().id(), material.overbright(), false));
    }

    static Layer effect(ParticleMaterialLibrary.Material material) {
      return new Layer(ParticleRenderTypes.effect(
          material.texture().id(), material.overbright(), material.ignoreDepth()));
    }
  }

  void attached(PoseStack pose, Layer layer, CustomGeometryRenderer geometry) {
    target.submitCustomGeometry(pose, layer.type(), geometry);
  }

  void shot(PoseStack pose, ParticleTexture texture, ShotParticleMaterial material, CustomGeometryRenderer geometry) {
    LinearParticleRenderer.submit(target, pose, ParticleRenderTypes.shot(texture.id(), material), geometry);
  }
}
