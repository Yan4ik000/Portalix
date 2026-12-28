package dev.portalix.client.compat;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.portalix.client.compat.iris.IrisRenderVersions;
import dev.portalix.client.compat.iris.IrisShaders;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public interface ShaderBackend extends ShaderRendering {
  ShaderBackend INSTANCE = IrisShaders.available()
      ? (IrisRenderVersions.NATIVE_BACKEND ? OptionalRenderServices.require(Native.class, "iris")
          : OptionalRenderServices.require(ShaderBackend.class, "iris")) : null;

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
