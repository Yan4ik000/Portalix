package dev.portalix.client.compat;

import com.mojang.blaze3d.pipeline.PipelineCache;

@FunctionalInterface
public interface TerrainPipelineVisitor {
  void accept(PipelineCache.Key key);
}
