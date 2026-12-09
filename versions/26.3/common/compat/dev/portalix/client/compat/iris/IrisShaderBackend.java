package dev.portalix.client.compat.iris;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import java.util.HashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShaderDefines;

public class IrisShaderBackend extends IrisBackend {
  private static final ShaderDefines SEPARATE_OCCLUSION =
      ShaderDefines.builder().define(SodiumShaderAbi.SEPARATE_OCCLUSION).build();
  private final Map<TerrainFormat, RenderPipeline> terrainFallbacks = new HashMap<>();

  private record TerrainFormat(RenderPipeline pipeline, VertexFormat format, boolean separateOcclusion) {}

  @Override
  public RenderPipeline terrainPipeline(RenderPipeline pipeline, VertexFormat format) {
    if (format == ChunkMeshFormats.COMPACT.getVertexFormat() || active()) return pipeline;
    // Iris keeps the compact binding as its override key, even for shared extended meshes.
    var terrain = new TerrainFormat(pipeline, format, WorldRenderingSettings.INSTANCE.shouldUseSeparateAo());
    return terrainFallbacks.computeIfAbsent(terrain, key -> {
      var variant = new PipelineVariant(key.pipeline, key.pipeline.getLocation().withSuffix("_portalix_terrain"))
          .geometry(key.format, key.pipeline.getPrimitiveTopology());
      if (key.separateOcclusion) variant.shaderDefines(SEPARATE_OCCLUSION);
      return variant.build();
    });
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
    var source = pipeline.getShaderDefines().flags().contains("EMISSIVE")
        ? RenderPipelines.EYES : RenderPipelines.ENTITY_SOLID;
    IrisPipelines.copyPipeline(source, pipeline);
  }

  @Override
  public void clearEffects() {
    clearTerrainFallbacks();
    super.clearEffects();
  }

  protected final void clearTerrainFallbacks() {
    terrainFallbacks.clear();
  }
}
