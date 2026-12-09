package dev.portalix.neoforge.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.client.compat.minecraft.PipelineVariant;

public final class NeoForgeClientPlatform extends NeoForgeFeatureClientPlatform {
  @Override
  public RenderPipeline pipeline(PipelineVariant variant) {
    return new NeoForgePipeline(variant);
  }

  private static final class NeoForgePipeline extends RenderPipeline {
    NeoForgePipeline(PipelineVariant variant) {
      super(
          variant.location(),
          variant.shaders(),
          variant.defines(),
          variant.layouts(),
          variant.colors(),
          variant.source().getDepthStencilState(),
          variant.source().getPolygonMode(),
          variant.source().isCull(),
          variant.bindings(),
          variant.topology(),
          variant.source().pushConstantSize(),
          variant.source().getSortKey());
    }
  }
}
