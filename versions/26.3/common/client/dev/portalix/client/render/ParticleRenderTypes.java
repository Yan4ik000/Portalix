package dev.portalix.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.portalix.PortalixMod;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class ParticleRenderTypes {
  private static final Map<ParticleRenderKey, RenderType> particleTypes = new HashMap<>();
  private static final Map<ParticlePipelineKey, ParticlePipelines> particlePipelines = new HashMap<>();

  public static void registerPipelines(Consumer<RenderPipeline> register) {
    for (var material : ShotParticleMaterial.values()) {
      var key = new ParticlePipelineKey(material.overbright, false, shotMode(material), true);
      var pipelines = particlePipelines.computeIfAbsent(key, ParticleRenderTypes::createParticlePipeline);
      register.accept(pipelines.classic);
      register.accept(pipelines.oit.accumulatePipeline());
    }
  }

  public static void visitSpritecards(Consumer<RenderPipeline> visitor) {
    particlePipelines.forEach((key, pipelines) -> {
      if (key.mode == ParticleMode.SPRITECARD && !key.linear) visitor.accept(pipelines.classic);
    });
  }

  public static void visitOit(Consumer<OitPipelineSet> visitor) {
    // Linear shots only draw the accumulation pass, registered separately above.
    particlePipelines.forEach((key, pipelines) -> {
      if (!key.linear) visitor.accept(pipelines.oit);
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
    var setup = RenderSetup.builder(pipelines.classic).withTexture("Sampler0", key.texture);
    setup.setOitPipelines(pipelines.oit);
    return RenderType.create(
        "portalix_effect_particle",
        setup.createRenderSetup());
  }

  private static ParticlePipelines createParticlePipeline(ParticlePipelineKey key) {
    String name = "effect_particle_" + key.overbright + (key.ignoreDepth ? "_noz" : "")
        + "_" + key.mode.name().toLowerCase(Locale.ROOT) + (key.linear ? "_linear" : "");
    var builder = RenderPipeline.builder()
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
    var colorTarget = new ColorTargetState(
        Optional.of(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)),
        key.linear ? GpuFormat.RGBA16_FLOAT : GpuFormat.RGBA8_UNORM,
        ColorTargetState.WRITE_ALL);
    var oitBuilder = OitPipelineSet.builder(
        "portalix_" + name, builder.withShaderDefine("OIT_ADDITIVE"));
    if (key.ignoreDepth) oitBuilder.withoutDepthTest();
    if (key.linear) oitBuilder.withAccumulateModifier(accumulate -> accumulate.withColorTargetState(colorTarget));
    var classic = builder
            .withLocation(PortalixMod.id("pipeline/" + name))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withColorTargetState(colorTarget)
            .withDepthStencilState(
                new DepthStencilState(
                    key.ignoreDepth ? CompareOp.ALWAYS_PASS : CompareOp.GREATER_THAN_OR_EQUAL,
                    false))
            .build();
    return new ParticlePipelines(key.linear ? classic : RenderPipelines.register(classic), oitBuilder.build());
  }

  public static void clear() {
    particleTypes.clear();
  }

  private record ParticlePipelines(RenderPipeline classic, OitPipelineSet oit) {}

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
