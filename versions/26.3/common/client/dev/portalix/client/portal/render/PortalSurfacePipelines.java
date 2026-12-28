package dev.portalix.client.portal.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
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
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.PortalixMod;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectPipelines;
import dev.portalix.client.compat.iris.IrisShaders;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;

public final class PortalSurfacePipelines {
  static final RenderPipeline SURFACE =
      surfacePipeline("portal").build();
  static final RenderPipeline TEMPORAL =
      surfacePipeline("portal_temporal")
          .withShaderDefine("PORTALIX_TEMPORAL")
          .withBindGroupLayout(BindGroupLayout.builder()
              .withUniform("PortalSceneDepth", UniformType.COMBINED_IMAGE_SAMPLER)
              .withUniform("PortalHistoryDepth", UniformType.COMBINED_IMAGE_SAMPLER)
              .build())
          .build();
  static final RenderPipeline IRIS_VIEW =
      surfacePipeline("portal_iris_view").withShaderDefine("PORTALIX_IRIS_VIEW").build();
  static final RenderPipeline IRIS_HAND =
      handSurfacePipeline("portal_iris_hand").build();

  static final ParticlePipelines REFRACTION =
      particlePipelines("portal_close_refraction", true, false);
  static final ParticlePipelines TRANSLUCENT_PARTICLES =
      particlePipelines("portal_translucent_particles", false, false);
  static final ParticlePipelines TINTED_PARTICLES =
      particlePipelines("portal_tinted_particles", false, true);

  private PortalSurfacePipelines() {}

  public static void registerPipelines(Consumer<RenderPipeline> register) {
    register.accept(SURFACE);
    register.accept(TEMPORAL);
    register.accept(IRIS_VIEW);
    register.accept(IRIS_HAND);
    for (var pipelines : List.of(REFRACTION, TRANSLUCENT_PARTICLES, TINTED_PARTICLES)) {
      register.accept(pipelines.classic());
      register.accept(pipelines.oit().depthBoundsPipeline());
      register.accept(pipelines.oit().transmittancePipeline());
      register.accept(pipelines.oit().accumulatePipeline());
    }
    register.accept(OitWavePipelines.WAVE_DEPTH);
    register.accept(OitWavePipelines.WAVE);
    register.accept(OitWavePipelines.LAYERED_WAVE);
    register.accept(PortalMarkerPass.PIPELINE);
  }

  public static void visitEffectPipelines(Consumer<RenderPipeline> visitor) {
    visitor.accept(IRIS_VIEW);
    visitor.accept(IRIS_HAND);
    visitor.accept(REFRACTION.classic());
    visitor.accept(TRANSLUCENT_PARTICLES.classic());
    visitor.accept(TINTED_PARTICLES.classic());
  }

  record ParticlePipelines(RenderPipeline classic, OitPipelineSet oit) {}

  private static ParticlePipelines particlePipelines(String name, boolean refraction, boolean tinted) {
    var builder = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withVertexShader(PortalixMod.id("core/portal_particle"))
        .withFragmentShader(PortalixMod.id(
            refraction ? "core/portal_particle_refract" : "core/portal_particle"))
        .withCull(false);
    if (refraction || tinted) builder.withBindGroupLayout(BindGroupLayouts.SAMPLER1);
    if (tinted) builder.withShaderDefine("PORTALIX_TINTED_PARTICLE");
    var oit = OitPipelineSet.builder("portalix_" + name, builder).build();
    var classic = builder
        .withLocation(PortalixMod.id("pipeline/" + name))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
        .build();
    return new ParticlePipelines(classic, oit);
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

  private static RenderPipeline.Builder surfacePipeline(String name) {
    return portalPipeline(name, RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("PortalScene", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PortalHistory", UniformType.COMBINED_IMAGE_SAMPLER).build())
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
  }

  private static RenderPipeline.Builder handSurfacePipeline(String name) {
    return surfacePipeline(name)
        .withShaderDefine("PORTALIX_IRIS_HAND")
        .withBindGroupLayout(
            BindGroupLayout.builder()
                .withUniform("PortalWorldDepth", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("PortalHandDepth", UniformType.COMBINED_IMAGE_SAMPLER)
                .build());
  }

  static void warmup() {
    RenderSystem.getCompiledPipeline(SURFACE);
    RenderSystem.getCompiledPipeline(TEMPORAL);
    RenderSystem.getCompiledPipeline(PortalMarkerPass.PIPELINE);
    RenderSystem.getCompiledPipeline(REFRACTION.classic());
    RenderSystem.getCompiledPipeline(TRANSLUCENT_PARTICLES.classic());
    RenderSystem.getCompiledPipeline(TINTED_PARTICLES.classic());
    if (IrisShaders.active()) return;
    var client = Minecraft.getInstance();
    if (client.gameRenderer.useImprovedTransparency() && ModResourceReload.bundledPortalRefraction()) {
      for (var set : List.of(REFRACTION.oit(), TRANSLUCENT_PARTICLES.oit(), TINTED_PARTICLES.oit())) {
        RenderSystem.getCompiledPipeline(set.depthBoundsPipeline());
        RenderSystem.getCompiledPipeline(set.transmittancePipeline());
        RenderSystem.getCompiledPipeline(set.accumulatePipeline());
      }
      RenderSystem.getCompiledPipeline(OitWavePipelines.WAVE_DEPTH);
      RenderSystem.getCompiledPipeline(OitWavePipelines.WAVE);
      if (OitRefractionLayers.supported())
        RenderSystem.getCompiledPipeline(OitWavePipelines.LAYERED_WAVE);
    }
  }

  static RenderPass begin(String label, GpuTextureView color, GpuTextureView depth) {
    return RenderSystem.getDevice().createCommandEncoder().createRenderPass(
        () -> label, color, Optional.empty(), depth, OptionalDouble.empty());
  }

  static void draw(PreparedRenderType type, StagedVertexBuffer.ExecuteInfo geometry, RenderPass pass, GpuFormat format) {
    var pipeline = IrisEffectPipelines.pipeline(type.pipeline(), format);
    if (pipeline != type.pipeline())
      type = new PreparedRenderType(
          type.name(), pipeline, null, type.dynamicTransforms(), type.scissorState(), type.textures());
    type.drawFromBuffer(geometry, pass);
  }

  static GpuTextureView view(AbstractTexture texture) {
    return texture.getTextureView();
  }

  static PreparedRenderType.Texture texture(String name, AbstractTexture texture) {
    return new PreparedRenderType.Texture(name, view(texture), texture.getSampler());
  }

  static boolean isWave(PreparedRenderType type) {
    return type.pipeline() == OitWavePipelines.WAVE;
  }

  static boolean supportsOit(PreparedRenderType type, OitStage stage) {
    return type.oitPipelineSet() != null;
  }

  static PreparedRenderType surface(RenderPipeline pipeline, GpuBufferSlice transform,
      List<PreparedRenderType.Texture> textures) {
    return new PreparedRenderType("Portal surface", pipeline, null, transform,
        new ScissorState(RenderSystem.getScissorStateForRenderTypeDraws()), textures);
  }

  static PreparedRenderType particles(ParticlePipelines pipelines, boolean postRefraction,
      GpuBufferSlice transform, List<PreparedRenderType.Texture> textures) {
    return new PreparedRenderType("Portal particles", postRefraction ? OitWavePipelines.WAVE : pipelines.classic,
        postRefraction ? null : pipelines.oit, transform,
        new ScissorState(RenderSystem.getScissorStateForRenderTypeDraws()), textures);
  }
}
