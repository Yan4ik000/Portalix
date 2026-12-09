package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.minecraft.client.renderer.RenderPipelines;

public final class IrisShaderBackend extends IrisBackend {
  @Override
  public boolean terrainSeparateOcclusion() {
    return WorldRenderingSettings.INSTANCE.shouldUseSeparateAo();
  }

  @Override
  public boolean overrides(RenderPipeline pipeline) {
    if (!active()) return false;
    if (pipeline.getLocation().getNamespace().equals("iris")) return true;
    return overridesGeometry(pipeline);
  }

  @Override
  public boolean overridesGeometry(RenderPipeline pipeline) {
    if (!active()) return false;
    var current = Iris.getPipelineManager().getPipelineNullable();
    return current instanceof IrisRenderingPipeline iris
        && IrisPipelines.getPipeline(iris, pipeline) != null;
  }

  @Override
  public void register(RenderPipeline pipeline) {
    if (!pipeline.getLocation().getNamespace().equals("portalix")) return;
    if (!pipeline.getShaderDefines().flags().contains("EMISSIVE")) {
      IrisPipelines.copyPipeline(RenderPipelines.ENTITY_SOLID, pipeline);
      return;
    }
    IrisPipelineState.registerEmissive(pipeline);
  }
}
