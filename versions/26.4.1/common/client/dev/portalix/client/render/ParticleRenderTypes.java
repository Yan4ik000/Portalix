package dev.portalix.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.portalix.PortalixMod;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class ParticleRenderTypes {
  private static final Map<ParticleRenderKey, RenderType> particleTypes = new HashMap<>();
  private static final Map<ParticlePipelineKey, Function<OitStage, RenderPipeline>> particlePipelines =
      new HashMap<>();
  private static final BindGroupLayout SHOT_TRANSMITTANCE = shotTransmittance();

  private static BindGroupLayout shotTransmittance() {
    var layout = BindGroupLayout.builder().withUniform("DepthBoundsSampler", UniformType.COMBINED_IMAGE_SAMPLER);
    for (int i = 0; i < LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT; i++)
      layout.withUniform("Bins" + i, UniformType.COMBINED_IMAGE_SAMPLER);
    return layout.build();
  }

  public static void registerPipelines(Consumer<PipelineCache.Key> register, boolean oit) {
    for (var material : ShotParticleMaterial.values()) {
      var key = new ParticlePipelineKey(material.overbright, false, shotMode(material), true);
      particlePipelines.computeIfAbsent(key, ParticleRenderTypes::createParticlePipeline);
    }
    var light = PortalPipelines.colorDepth(GpuFormat.RGBA16_FLOAT, GpuFormat.D32_FLOAT).subpass(0);
    particlePipelines.forEach((key, pipelines) -> {
      var subpass = key.linear ? light : RenderPassLayouts.COLOR_DEPTH.subpass(0);
      register.accept(new PipelineCache.Key(pipelines.apply(null), subpass));
      if (!oit) return;
      if (key.linear) {
        register.accept(new PipelineCache.Key(pipelines.apply(OitStage.ACCUMULATE), light));
      } else {
        for (var stage : OitStage.values())
          register.accept(new PipelineCache.Key(pipelines.apply(stage), stage.subpass()));
      }
    });
  }

  public static void visitSpritecards(Consumer<RenderPipeline> visitor) {
    particlePipelines.forEach((key, pipelines) -> {
      if (key.mode == ParticleMode.SPRITECARD && !key.linear) visitor.accept(pipelines.apply(null));
    });
  }

  public static RenderType effect(Identifier texture, int overbright, boolean ignoreDepth) {
    return effect(texture, overbright, ignoreDepth, ParticleMode.ADDITIVE, false);
  }

  public static RenderType spritecard(Identifier texture, int overbright, boolean ignoreDepth) {
    return effect(texture, overbright, ignoreDepth, ParticleMode.SPRITECARD, false);
  }

  public static RenderType shot(Identifier texture, ShotParticleMaterial material) {
    return effect(texture, material.overbright, false, shotMode(material), true);
  }

  private static ParticleMode shotMode(ShotParticleMaterial material) {
    return material.tinted ? ParticleMode.TINTED : ParticleMode.SPRITECARD;
  }

  private static RenderType effect(
      Identifier texture, int overbright, boolean ignoreDepth, ParticleMode mode, boolean linear) {
    var key = new ParticleRenderKey(texture, overbright, ignoreDepth, mode, linear);
    return particleTypes.computeIfAbsent(key, ParticleRenderTypes::createParticleType);
  }

  private static RenderType createParticleType(ParticleRenderKey key) {
    var pipelineKey = new ParticlePipelineKey(key.overbright, key.ignoreDepth, key.mode, key.linear);
    var pipelines =
        particlePipelines.computeIfAbsent(pipelineKey, ParticleRenderTypes::createParticlePipeline);
    var setup = RenderSetup.builder(pipelines).withTexture("Sampler0", key.texture);
    return RenderType.create(
        "portalix_effect_particle",
        setup.createRenderSetup());
  }

  private static Function<OitStage, RenderPipeline> createParticlePipeline(ParticlePipelineKey key) {
    if (!key.linear) return PortalPipelines.variants(stage -> create(key, stage));
    // Shot light is resolved into a floating-point target after the world pass.
    var classic = create(key, null);
    var accumulate = create(key, OitStage.ACCUMULATE);
    return stage -> stage == null ? classic : stage == OitStage.ACCUMULATE ? accumulate : null;
  }

  private static RenderPipeline create(ParticlePipelineKey key, OitStage stage) {
    String name = "effect_particle_" + key.overbright + (key.ignoreDepth ? "_noz" : "")
        + "_" + key.mode.name().toLowerCase(Locale.ROOT) + (key.linear ? "_linear" : "");
    if (stage != null) name += "_" + stage.name().toLowerCase(Locale.ROOT);
    var builder = PortalPipelines.builder(key.linear ? null : stage)
        .withLocation(PortalixMod.id("pipeline/" + name))
        .withFragmentShader(PortalixMod.id("core/effect_particle"))
        .withVertexShader(PortalixMod.id("core/effect_particle"))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withShaderDefine("PARTICLE_OVERBRIGHT", key.overbright)
        .withShaderDefine("PARTICLE_SPRITECARD", key.mode != ParticleMode.ADDITIVE ? 1 : 0)
        .withShaderDefine("PARTICLE_TINTED", key.mode == ParticleMode.TINTED ? 1 : 0)
        .withShaderDefine("PARTICLE_LINEAR_OUTPUT", key.linear ? 1 : 0)
        .withCull(false);
    if (stage == null || key.linear) {
      builder.withBindGroupLayout(BindGroupLayouts.PROJECTION)
          .withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)))
          .withDepthStencilState(new DepthStencilState(
              key.ignoreDepth ? CompareOp.ALWAYS_PASS : CompareOp.GREATER_THAN_OR_EQUAL, false));
      if (stage != null) {
        builder.withShaderDefine("PORTALIX_SHOT_TRANSMITTANCE")
            .withShaderDefine("OIT_NUMBER_OF_DEPTH_BINS", LevelRenderer.OIT_NUMBER_OF_DEPTH_BINS)
            .withShaderDefine("OIT_TRANSMITTANCE_TARGET_COUNT", LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT)
            .withBindGroupLayout(SHOT_TRANSMITTANCE);
      }
    } else {
      builder.withShaderDefine("OIT_ADDITIVE");
      if (key.ignoreDepth) builder.withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false));
    }
    return builder.build();
  }

  public static void clear() {
    particleTypes.clear();
  }

  private record ParticleRenderKey(
      Identifier texture, int overbright, boolean ignoreDepth, ParticleMode mode, boolean linear) {}

  private record ParticlePipelineKey(
      int overbright, boolean ignoreDepth, ParticleMode mode, boolean linear) {}

  private enum ParticleMode {
    ADDITIVE,
    SPRITECARD,
    TINTED
  }
}
