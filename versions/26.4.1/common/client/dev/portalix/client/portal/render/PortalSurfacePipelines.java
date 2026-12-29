package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.PortalixMod;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.render.PortalPipelines;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.texture.TextureHandle;

public final class PortalSurfacePipelines {
  static final RenderPipeline SURFACE =
      surfacePipeline("portal", true).build();
  static final RenderPipeline TEMPORAL =
      surfacePipeline("portal_temporal", true)
          .withShaderDefine("PORTALIX_TEMPORAL")
          .withBindGroupLayout(BindGroupLayout.builder()
              .withUniform("PortalSceneDepth", UniformType.COMBINED_IMAGE_SAMPLER)
              .withUniform("PortalHistoryDepth", UniformType.COMBINED_IMAGE_SAMPLER)
              .build())
          .build();
  static final RenderPipeline IRIS_VIEW =
      surfacePipeline("portal_iris_view", false).withShaderDefine("PORTALIX_IRIS_VIEW").build();
  static final RenderPipeline IRIS_HAND =
      handSurfacePipeline("portal_iris_hand").build();

  static final Function<OitStage, RenderPipeline> REFRACTION =
      particlePipelines("portal_close_refraction", true, false);
  static final Function<OitStage, RenderPipeline> TRANSLUCENT_PARTICLES =
      particlePipelines("portal_translucent_particles", false, false);
  static final Function<OitStage, RenderPipeline> TINTED_PARTICLES =
      particlePipelines("portal_tinted_particles", false, true);

  private PortalSurfacePipelines() {}

  public static void registerPipelines(Consumer<PipelineCache.Key> register, boolean oit) {
    var main = RenderPassLayouts.COLOR_DEPTH.subpass(0);
    for (var pipeline : List.of(SURFACE, TEMPORAL, IRIS_VIEW, IRIS_HAND,
        PortalMarkerPass.PIPELINE)) register.accept(new PipelineCache.Key(pipeline, main));
    for (var particles : List.of(REFRACTION, TRANSLUCENT_PARTICLES, TINTED_PARTICLES)) {
      register.accept(new PipelineCache.Key(particles.apply(null), main));
      if (oit) {
        for (var stage : OitStage.values())
          register.accept(new PipelineCache.Key(particles.apply(stage), stage.subpass()));
      }
    }
    if (!oit) return;
    register.accept(new PipelineCache.Key(OitWavePipelines.WAVE_DEPTH, RenderPassLayouts.DEPTH_ONLY.subpass(0)));
    register.accept(new PipelineCache.Key(OitWavePipelines.WAVE, RenderPassLayouts.COLOR_ONLY.subpass(0)));
    register.accept(new PipelineCache.Key(OitWavePipelines.LAYERED_WAVE, RenderPassLayouts.COLOR_ONLY.subpass(0)));
  }

  public static void visitEffectPipelines(Consumer<RenderPipeline> visitor) {
    visitor.accept(IRIS_VIEW);
    visitor.accept(IRIS_HAND);
    visitor.accept(REFRACTION.apply(null));
    visitor.accept(TRANSLUCENT_PARTICLES.apply(null));
    visitor.accept(TINTED_PARTICLES.apply(null));
  }

  private static Function<OitStage, RenderPipeline> particlePipelines(String name, boolean refraction, boolean tinted) {
    return PortalPipelines.variants(stage -> {
      String suffix = stage == null ? "" : "_" + stage.name().toLowerCase(Locale.ROOT);
      var builder = PortalPipelines.emissive(stage)
          .withLocation(PortalixMod.id("pipeline/" + name + suffix))
          .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
          .withVertexShader(PortalixMod.id("core/portal_particle"))
          .withFragmentShader(PortalixMod.id(
              refraction ? "core/portal_particle_refract" : "core/portal_particle"))
          .withCull(false);
      if (refraction || tinted) builder.withBindGroupLayout(BindGroupLayouts.SAMPLER1);
      if (tinted) builder.withShaderDefine("PORTALIX_TINTED_PARTICLE");
      if (stage == null)
        builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
      return builder.build();
    });
  }

  private static RenderPipeline.Builder portalPipeline(String name, RenderPipeline.Builder builder) {
    return builder
        .withLocation(PortalixMod.id("pipeline/" + name))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withVertexShader(PortalixMod.id("core/portal"))
        .withFragmentShader(PortalixMod.id("core/portal"))
        .withCull(false)
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
  }

  private static RenderPipeline.Builder surfacePipeline(String name, boolean writeDepth) {
    return portalPipeline(name, PortalPipelines.emissive(null))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("PortalScene", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PortalHistory", UniformType.COMBINED_IMAGE_SAMPLER).build())
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        // A clipped backing wall leaves no depth to occlude later clouds and weather.
        // Iris composites the view after those passes and owns its depth attachments.
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, writeDepth));
  }

  private static RenderPipeline.Builder handSurfacePipeline(String name) {
    return surfacePipeline(name, false)
        .withShaderDefine("PORTALIX_IRIS_HAND")
        .withBindGroupLayout(
            BindGroupLayout.builder()
                .withUniform("PortalWorldDepth", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("PortalHandDepth", UniformType.COMBINED_IMAGE_SAMPLER)
                .build());
  }

  static void warmup() {
    var mainPass = RenderPassLayouts.COLOR_DEPTH.subpass(0);
    RenderSystem.getCompiledPipeline(SURFACE, mainPass);
    RenderSystem.getCompiledPipeline(TEMPORAL, mainPass);
    RenderSystem.getCompiledPipeline(PortalMarkerPass.PIPELINE, mainPass);
    RenderSystem.getCompiledPipeline(REFRACTION.apply(null), mainPass);
    RenderSystem.getCompiledPipeline(TRANSLUCENT_PARTICLES.apply(null), mainPass);
    RenderSystem.getCompiledPipeline(TINTED_PARTICLES.apply(null), mainPass);
    if (IrisShaders.active()) return;
    var client = Minecraft.getInstance();
    if (client.gameRenderer.useImprovedTransparency() && ModResourceReload.bundledPortalRefraction()) {
      for (var particles : List.of(REFRACTION, TRANSLUCENT_PARTICLES, TINTED_PARTICLES)) {
        for (var stage : OitStage.values()) {
          var pipeline = particles.apply(stage);
          RenderSystem.getCompiledPipeline(pipeline, stage.subpass());
          RenderSystem.getCompiledPipeline(pipeline, OitRefractionLayers.subpass(stage.subpass()));
        }
      }
      RenderSystem.getCompiledPipeline(OitWavePipelines.WAVE_DEPTH, RenderPassLayouts.DEPTH_ONLY.subpass(0));
      RenderSystem.getCompiledPipeline(OitWavePipelines.WAVE, RenderPassLayouts.COLOR_ONLY.subpass(0));
      RenderSystem.getCompiledPipeline(OitWavePipelines.LAYERED_WAVE, RenderPassLayouts.COLOR_ONLY.subpass(0));
    }
  }

  static RenderPass begin(String label, GpuTextureView color, GpuTextureView depth) {
    return RenderSystem.getDevice().createCommandEncoder().createRenderPass(
        () -> label, PortalPipelines.colorDepth(color.texture().getFormat(), depth.texture().getFormat()),
        color, Optional.empty(), depth, OptionalDouble.empty());
  }

  static void draw(PreparedRenderType type, StagedVertexBuffer.ExecuteInfo geometry, RenderPass pass, GpuFormat format) {
    type.drawFromBuffer(geometry, pass);
  }

  static GpuTextureView view(TextureHandle texture) {
    return texture.textureView();
  }

  static PreparedRenderType.Texture texture(String name, TextureHandle texture) {
    return new PreparedRenderType.Texture(name, view(texture), texture.sampler());
  }

  static boolean isWave(PreparedRenderType type) {
    return type.pipelineProvider().apply(null) == OitWavePipelines.WAVE;
  }

  static boolean supportsOit(PreparedRenderType type, OitStage stage) {
    return type.pipelineProvider().apply(stage) != null;
  }

  static PreparedRenderType surface(RenderPipeline pipeline, GpuBufferSlice transform,
      List<PreparedRenderType.Texture> textures) {
    return new PreparedRenderType("Portal surface", stage -> stage == null ? pipeline : null, transform, textures);
  }

  static PreparedRenderType particles(Function<OitStage, RenderPipeline> pipelines, boolean postRefraction,
      GpuBufferSlice transform, List<PreparedRenderType.Texture> textures) {
    if (postRefraction) return surface(OitWavePipelines.WAVE, transform, textures);
    return new PreparedRenderType("Portal particles", pipelines, transform, textures);
  }
}
