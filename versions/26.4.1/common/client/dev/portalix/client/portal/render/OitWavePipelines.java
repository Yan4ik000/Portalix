package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.PortalixMod;
import dev.portalix.client.render.PortalPipelines;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public final class OitWavePipelines {
  static final String TRANSMITTANCE = "Bins";
  static final RenderPipeline WAVE_DEPTH = PortalPipelines.emissive(null)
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
        "shaders/include/oit.glsl",
        "shaders/include/oit_common.glsl",
        "shaders/include/oit_depth_sample.glsl",
        "shaders/include/oit_sample.glsl",
        "shaders/include/oit_depth_bounds.glsl",
        "shaders/include/oit_add_transmittance.glsl"
    };
  }

  private static RenderPipeline.Builder wavePipeline(String name) {
    var bins = BindGroupLayout.builder().withUniform("DepthBoundsSampler", UniformType.COMBINED_IMAGE_SAMPLER);
    for (int i = 0; i < LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT; i++)
      bins.withUniform("Bins" + i, UniformType.COMBINED_IMAGE_SAMPLER);
    return PortalPipelines.emissive(null)
          .withShaderDefine("OIT_NUMBER_OF_DEPTH_BINS", LevelRenderer.OIT_NUMBER_OF_DEPTH_BINS)
          .withShaderDefine("OIT_TRANSMITTANCE_TARGET_COUNT", LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT)
          .withLocation(PortalixMod.id("pipeline/" + name))
          .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
          .withVertexShader(PortalixMod.id("core/portal_particle"))
          .withFragmentShader(PortalixMod.id("core/portal_oit_refraction"))
          .withBindGroupLayout(bins.build())
          .withBindGroupLayout(OitPortalRefraction.samplers("OpaqueColor", "OpaqueDepth", "CompositedColor"))
          .withColorTargetState(new ColorTargetState(
              Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_COLOR))
          .withDepthStencilState(Optional.empty())
          .withCull(false);
  }

  static RenderPass depthPass(GpuTextureView waveDepth) {
    var descriptor = RenderPassDescriptor.builder(() -> "Portal refraction depth", RenderPassLayouts.DEPTH_ONLY);
    descriptor.withAttachment(waveDepth);
    return RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build());
  }

  static RenderPass colorPass(RenderTarget target) {
    return RenderSystem.getDevice().createCommandEncoder().createRenderPass(
        () -> "Portal refraction", RenderPassLayouts.COLOR_ONLY, target.getColorTextureView(), Optional.empty());
  }

  static RenderPipeline composite(boolean layered, RenderTarget target) {
    return layered ? LAYERED_WAVE : WAVE;
  }

  static void draw(List<OitPortalRefraction.Wave> waves, RenderPipeline pipeline, RenderPass pass) {
    for (var wave : waves) {
      var type = wave.material();
      if (pipeline != WAVE)
        type = new PreparedRenderType(type.name(), stage -> pipeline, type.dynamicTransforms(), type.textures());
      type.drawFromBuffer(wave.geometry(), pass);
    }
  }
}
