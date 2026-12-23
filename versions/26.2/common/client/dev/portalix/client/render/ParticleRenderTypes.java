package dev.portalix.client.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.portalix.PortalixMod;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class ParticleRenderTypes {
  private static final RenderPipeline ADDITIVE =
      RenderPipeline.builder(new Snippet[] {RenderPipelines.ENTITY_EMISSIVE_SNIPPET})
          .withLocation(PortalixMod.id("pipeline/additive"))
          .withShaderDefine("NO_OVERLAY")
          .withShaderDefine("NO_CARDINAL_LIGHTING")
          .withColorTargetState(
              new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)))
          .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
          .withCull(false)
          .build();
  private static final Map<Identifier, RenderType> additiveTypes = new HashMap<>();
  private static final Map<ParticleRenderKey, RenderType> particleTypes = new HashMap<>();
  private static final Map<ParticlePipelineKey, RenderPipeline> particlePipelines = new HashMap<>();
  private static final OutputTarget PARTICLES_TARGET =
      new OutputTarget(
          "portalix_particles",
          () -> {
            Minecraft client = Minecraft.getInstance();
            var target = client.levelRenderer.particlesTarget();
            return target != null ? target : client.gameRenderer.mainRenderTarget();
          });

  public static void registerPipelines(Consumer<RenderPipeline> register) {
    register.accept(ADDITIVE);
    for (var material : ShotParticleMaterial.values()) {
      var key = new ParticlePipelineKey(material.overbright, false, shotMode(material), true);
      register.accept(particlePipelines.computeIfAbsent(key, ParticleRenderTypes::createParticlePipeline));
    }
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
    var pipeline =
        particlePipelines.computeIfAbsent(pipelineKey, ParticleRenderTypes::createParticlePipeline);
    var setup = RenderSetup.builder(pipeline).withTexture("Sampler0", key.texture);
    if (key.linear) setup.setOutputTarget(PARTICLES_TARGET);
    return RenderType.create(
        key.linear ? "portalix_shot_particle" : "portalix_effect_particle", setup.createRenderSetup());
  }

  private static RenderPipeline createParticlePipeline(ParticlePipelineKey key) {
    var pipeline =
        RenderPipeline.builder(new Snippet[] {RenderPipelines.ENTITY_EMISSIVE_SNIPPET})
            .withLocation(
                PortalixMod.id(
                    "pipeline/effect_particle_"
                        + key.overbright
                        + (key.ignoreDepth ? "_noz" : "")
                        + "_"
                        + key.mode.name().toLowerCase(Locale.ROOT)
                        + (key.linear ? "_linear" : "")))
            .withFragmentShader(PortalixMod.id("core/effect_particle"))
            .withVertexShader(PortalixMod.id("core/effect_particle"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withShaderDefine("NO_OVERLAY")
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withShaderDefine("PARTICLE_OVERBRIGHT", key.overbright)
            .withShaderDefine("PARTICLE_SPRITECARD", key.mode != ParticleMode.ADDITIVE ? 1 : 0)
            .withShaderDefine("PARTICLE_TINTED", key.mode == ParticleMode.TINTED ? 1 : 0)
            .withShaderDefine("PARTICLE_LINEAR_OUTPUT", key.linear ? 1 : 0)
            .withColorTargetState(
                new ColorTargetState(
                    Optional.of(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)),
                    key.linear ? GpuFormat.RGBA16_FLOAT : GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_ALL))
            .withDepthStencilState(
                new DepthStencilState(
                    key.ignoreDepth ? CompareOp.ALWAYS_PASS : CompareOp.GREATER_THAN_OR_EQUAL,
                    false))
            .withCull(false)
            .build();
    return key.linear ? pipeline : RenderPipelines.register(pipeline);
  }

  public static RenderType additive(Identifier texture) {
    return additiveTypes.computeIfAbsent(
        texture,
        t ->
            RenderType.create(
                "portalix_additive",
                RenderSetup.builder(ADDITIVE).withTexture("Sampler0", t).createRenderSetup()));
  }

  public static void clear() {
    additiveTypes.clear();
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
