package dev.portalix.fabric.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.client.compat.minecraft.PipelineVariant;

public final class FabricClientPlatform extends FabricFeatureClientPlatform {
  @Override
  public RenderPipeline pipeline(PipelineVariant variant) {
    return new FabricPipeline(variant);
  }

  private static final class FabricPipeline extends RenderPipeline {
    private final boolean guiDrawMode;

    FabricPipeline(PipelineVariant variant) {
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
      guiDrawMode = variant.source().usePipelineDrawModeForGui();
    }

    @Override
    public boolean usePipelineDrawModeForGui() {
      return guiDrawMode;
    }
  }
}
