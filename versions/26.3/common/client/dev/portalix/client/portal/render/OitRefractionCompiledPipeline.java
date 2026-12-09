package dev.portalix.client.portal.render;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;

public interface OitRefractionCompiledPipeline {
  void portalix$setVariant(OitRefractionPipeline variant);

  CompiledRenderPipeline portalix$captureVariant(OitRefractionLayers layers);
}
