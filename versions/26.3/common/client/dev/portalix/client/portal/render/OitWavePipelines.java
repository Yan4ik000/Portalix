package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.iris.IrisEffectPipelines;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public final class OitWavePipelines {
  static final String TRANSMITTANCE = "Coeff";
  static final RenderPipeline WAVE_DEPTH = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
      .withLocation(PortalixMod.id("pipeline/portal_wave_depth"))
      .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
      .withVertexShader(PortalixMod.id("core/portal_particle"))
      .withFragmentShader(PortalixMod.id("core/portal_wave_depth"))
      .withBindGroupLayout(OitPortalRefraction.samplers("OpaqueDepth"))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
      .withCull(false)
      .build();
  static final RenderPipeline WAVE = wavePipeline("portal_oit_refraction").build();
  static final RenderPipeline LAYERED_WAVE = wavePipeline("portal_oit_refraction_layered")
      .withShaderDefine("PORTALIX_LAYERED_REFRACTION")
      .withBindGroupLayout(OitPortalRefraction.samplers("PortalWaveDepth", "PortalForeground", "PortalAccumulated"))
      .build();

  private OitWavePipelines() {}

  public static String[] vanillaShaderResources() {
    return new String[] {
        "shaders/include/oit_common.glsl",
        "shaders/include/oit_depth_sample.glsl",
        "shaders/include/oit_sample.glsl"
    };
  }

  private static RenderPipeline.Builder wavePipeline(String name) {
    return RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET, RenderPipelines.OIT_SNIPPET)
          .withLocation(PortalixMod.id("pipeline/" + name))
          .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
          .withVertexShader(PortalixMod.id("core/portal_particle"))
          .withFragmentShader(PortalixMod.id("core/portal_oit_refraction"))
          .withBindGroupLayout(BindGroupLayouts.OIT_COEFFS_DEPTH_BOUNDS_SAMPLER)
          .withBindGroupLayout(OitPortalRefraction.samplers("OpaqueColor", "OpaqueDepth", "CompositedColor"))
          .withColorTargetState(new ColorTargetState(
              Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
          .withDepthStencilState(Optional.empty())
          .withCull(false);
  }

  static RenderPass depthPass(GpuTextureView waveDepth) {
    var descriptor = RenderPassDescriptor.builder(() -> "Portal refraction depth")
        .withDepthAttachment(waveDepth).build();
    return RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor);
  }

  static RenderPass colorPass(RenderTarget target) {
    return RenderSystem.getDevice().createCommandEncoder().createRenderPass(
        () -> "Portal refraction", target.getColorTextureView(), Optional.empty());
  }

  static RenderPipeline composite(boolean layered, RenderTarget target) {
    return IrisEffectPipelines.pipeline(layered ? LAYERED_WAVE : WAVE, target.getColorTexture().getFormat());
  }

  static void draw(List<OitPortalRefraction.Wave> waves, RenderPipeline pipeline, RenderPass pass) {
    for (var wave : waves) {
      var type = wave.material();
      if (pipeline != WAVE)
        type = new PreparedRenderType(type.name(), pipeline, null, type.dynamicTransforms(),
            type.scissorState(), type.textures());
      type.drawFromBuffer(wave.geometry(), pass);
    }
  }
}
