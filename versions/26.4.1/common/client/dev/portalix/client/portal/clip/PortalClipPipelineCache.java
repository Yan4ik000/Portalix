package dev.portalix.client.portal.clip;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.MinecraftShaderAbi;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import java.util.concurrent.ConcurrentMap;

public final class PortalClipPipelineCache {
  // Reload can prepare the next shader cache while the previous one still draws the overlay.
  // Weak identity keys keep both generations usable without retaining old dynamic pipelines.
  private static final ConcurrentMap<RenderPipeline, RenderPipeline> VARIANTS =
      new MapMaker().weakKeys().makeMap();

  private PortalClipPipelineCache() {}

  public static RenderPipeline select(RenderPipeline pipeline) {
    return PortalClipping.active() && !IrisShaders.overrides(pipeline)
        ? clipped(pipeline)
        : pipeline;
  }

  public static RenderPipeline clipped(RenderPipeline pipeline) {
    if (MinecraftShaderAbi.screen(pipeline.getShaders().get(ShaderType.VERTEX))) return pipeline;
    if (pipeline.getShaderDefines().flags().contains("PORTALIX_CLIP")) return pipeline;
    return VARIANTS.computeIfAbsent(pipeline, source -> {
      var builder = PipelineVariant.builder(source).withLocation(source.getLocation().withSuffix("_portal_clip"));
      // Sodium already uses the camera fraction in this block for unclipped terrain.
      if (!source.getBindGroupLayouts().contains(PortalClipping.LAYOUT))
        builder.withBindGroupLayout(PortalClipping.LAYOUT);
      return builder.withShaderDefine("PORTALIX_CLIP").build();
    });
  }
}
