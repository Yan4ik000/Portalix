package dev.portalix.client.compat;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;

@FunctionalInterface
public interface TerrainPipelineVisitor {
  void accept(RenderPipeline pipeline);
}
