package dev.portalix.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;

public final class PortalPipelines {
  private static final Map<GpuFormat, RenderPassLayout> COLORS = new EnumMap<>(GpuFormat.class);
  private static final Map<GpuFormat, Map<GpuFormat, RenderPassLayout>> DEPTHS =
      new EnumMap<>(GpuFormat.class);

  private PortalPipelines() {}

  public static RenderPassLayout color(GpuFormat color) {
    if (color == GpuFormat.RGBA8_UNORM) return RenderPassLayouts.COLOR_ONLY;
    return COLORS.computeIfAbsent(color, format -> RenderPassLayout.simple("Portal color " + format, format, 1));
  }

  public static RenderPassLayout colorDepth(GpuFormat color, GpuFormat depth) {
    if (color == GpuFormat.RGBA8_UNORM && depth == GpuFormat.D32_FLOAT)
      return RenderPassLayouts.COLOR_DEPTH;
    var layouts = DEPTHS.computeIfAbsent(depth, ignored -> new EnumMap<>(GpuFormat.class));
    return layouts.computeIfAbsent(color, format ->
        RenderPassLayout.simple("Portal color " + format + " with " + depth, format, 1, depth));
  }

  public static RenderPipeline.Builder builder(OitStage stage) {
    if (stage == null) return RenderPipeline.builder();
    return RenderPipeline.builder(switch (stage) {
      case DEPTH_BOUNDS -> RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET;
      case TRANSMITTANCE -> RenderPipelines.OIT_TRANSMITTANCE_SNIPPET;
      case ACCUMULATE -> RenderPipelines.OIT_ACCUMULATE_SNIPPET;
    });
  }

  public static RenderPipeline.Builder emissive(OitStage stage) {
    var pipeline = builder(stage);
    // The OIT snippets already bind the projection and global uniforms.
    if (stage == null) pipeline.withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.GLOBALS);
    return pipeline.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .withBindGroupLayout(BindGroupLayouts.LIGHTING)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withVertexShader("core/entity")
        .withFragmentShader("core/entity")
        .withShaderDefine("EMISSIVE")
        .withVertexBinding(0, DefaultVertexFormat.ENTITY)
        .withPrimitiveTopology(PrimitiveTopology.QUADS);
  }

  // Precompilation, clipping and feature rendering must all see the same pipeline identities.
  public static Function<OitStage, RenderPipeline> variants(Function<OitStage, RenderPipeline> create) {
    var classic = create.apply(null);
    var variants = new EnumMap<OitStage, RenderPipeline>(OitStage.class);
    for (var stage : OitStage.values()) variants.put(stage, create.apply(stage));
    return stage -> stage == null ? classic : variants.get(stage);
  }
}
