package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.particle.PortalParticleFrustum;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ParticleEngine.class)
abstract class PortalParticleEngineMixin {
  @WrapMethod(method = "render")
  private void portalix$renderParticles(LightTexture light, Camera camera, float partialTick,
      Operation<Void> original) {
    if (!PortalSceneManager.hasParticleViews() || !ModResourceReload.vanillaParticleTransform()) {
      original.call(light, camera, partialTick);
      return;
    }
    PortalParticleFrustum.begin(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix());
    try {
      original.call(light, camera, partialTick);
    } finally {
      PortalParticleFrustum.end();
    }
  }
}
