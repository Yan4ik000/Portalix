package dev.portalix.client.compat;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public interface ShaderBackend extends ShaderRendering {
  ShaderBackend INSTANCE = OptionalRenderServices.load(Native.class, "iris");

  interface Native extends ShaderBackend {}

  boolean overrides(RenderPipeline pipeline);
  boolean overridesGeometry(RenderPipeline pipeline);
  RenderPipeline terrainPipeline(RenderPipeline pipeline, VertexFormat format);
  void register(RenderPipeline pipeline);
  void clearEffects();
  void endFrame();
  PortalDepthTextures portalDepthTextures();
  void clearComposite();

  record PortalDepthTextures(PreparedRenderType.Texture world, PreparedRenderType.Texture hand) {}
}
