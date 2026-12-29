package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import java.util.HashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;

abstract class IrisShaderBackend extends IrisSceneBackend {
  private final Map<TerrainFormat, RenderPipeline> terrainFallbacks = new HashMap<>();

  private record TerrainFormat(RenderPipeline pipeline, VertexFormat format, boolean separateOcclusion) {}

  @Override
  public RenderPipeline terrainPipeline(RenderPipeline pipeline, VertexFormat format) {
    if (format == ChunkMeshFormats.COMPACT.getVertexFormat() || active()) return pipeline;
    // Iris keeps the compact binding as its override key, even for shared extended meshes.
    var terrain = new TerrainFormat(pipeline, format, WorldRenderingSettings.INSTANCE.shouldUseSeparateAo());
    return terrainFallbacks.computeIfAbsent(terrain, key -> {
      var variant = PipelineVariant.builder(key.pipeline)
          .withLocation(key.pipeline.getLocation().withSuffix("_portalix_terrain"))
          .withVertexBinding(0, key.format);
      if (key.separateOcclusion) variant.withShaderDefine(SodiumShaderAbi.SEPARATE_OCCLUSION);
      return variant.build();
    });
  }

  @Override
  public boolean overrides(RenderPipeline pipeline) {
    if (!active()) return false;
    return pipeline.getLocation().getNamespace().equals("iris") || overridesGeometry(pipeline);
  }

  @Override
  public boolean overridesGeometry(RenderPipeline pipeline) {
    var current = Iris.getPipelineManager().getPipelineNullable();
    return current instanceof IrisRenderingPipeline iris
        && IrisPipelines.getPipeline(iris, pipeline) != null;
  }

  @Override
  public void register(RenderPipeline pipeline) {
    if (!pipeline.getLocation().getNamespace().equals("portalix")) return;
    var variant = pipeline.getShaderDefines().flags().contains("EMISSIVE")
        ? EntityRenderPipelineVariant.EYES : EntityRenderPipelineVariant.SOLID;
    IrisPipelines.copyPipeline(RenderPipelines.entity(new RenderPipelines.EntityParameters(variant, null)), pipeline);
  }

  protected final void clearTerrainFallbacks() {
    terrainFallbacks.clear();
  }

  @Override
  public void clearComposite() {
    IrisPortalComposite.clear();
  }
}
