package dev.portalix.client.compat;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.rendertype.RenderSetup.TextureAndSampler;

public interface ShaderBackend extends ShaderRendering {
  ShaderBackend INSTANCE = OptionalRenderServices.load(ShaderBackend.class, "iris");

  boolean overrides(RenderPipeline pipeline);
  boolean overridesGeometry(RenderPipeline pipeline);
  boolean terrainSeparateOcclusion();
  void register(RenderPipeline pipeline);
  void clearEffects();
  void endFrame();
  PortalDepthTextures portalDepthTextures();
  void clearComposite();

  record PortalDepthTextures(TextureAndSampler world, TextureAndSampler hand) {}
}
