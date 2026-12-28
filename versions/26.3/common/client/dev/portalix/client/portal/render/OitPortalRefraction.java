package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.RenderTargetDescriptor.TextureProperties;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public final class OitPortalRefraction implements AutoCloseable {
  private final GraphicsResourceAllocator resources;
  private final RenderTarget target;
  private final List<Wave> waves;
  private final Target opaque;
  private OitRefractionLayers layers;

  OitPortalRefraction(GraphicsResourceAllocator resources, RenderTarget target, List<Wave> waves) {
    this.resources = resources;
    this.target = target;
    this.waves = waves;
    opaque = acquire(target.getColorTexture().getFormat(),
        new TextureProperties(null, target.getDepthTexture().getFormat()));
  }

  public static String[] shaderResources() {
    return new String[] {
        "shaders/" + OitWavePipelines.WAVE.getShaders().get(ShaderType.VERTEX).getPath() + ".vsh",
        "shaders/" + OitWavePipelines.WAVE.getShaders().get(ShaderType.FRAGMENT).getPath() + ".fsh",
        "shaders/" + OitWavePipelines.WAVE_DEPTH.getShaders().get(ShaderType.FRAGMENT).getPath() + ".fsh",
        "shaders/include/portal_particle_depth.glsl",
        "shaders/include/oit_sample.glsl"
    };
  }

  static BindGroupLayout samplers(String... names) {
    var builder = BindGroupLayout.builder();
    for (String name : names) builder.withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER);
    return builder.build();
  }

  void captureOpaque() {
    opaque.texture.copyColorFrom(target);
    opaque.texture.copyDepthFrom(target);
    layers = OitRefractionLayers.create(resources, opaque.texture);
    if (layers == null) return;
    try (var pass = OitWavePipelines.depthPass(layers.waveDepth())) {
      pass.setUniform("OpaqueDepth", opaque.texture.getDepthTextureView(),
          RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
      OitWavePipelines.draw(waves, OitWavePipelines.WAVE_DEPTH, pass);
    }
  }

  OitRefractionLayers layers() {
    return layers;
  }

  record Wave(PreparedRenderType material, StagedVertexBuffer.ExecuteInfo geometry) {}

  void draw(GpuTextureView depthBounds, List<GpuTextureView> transmittance, GpuTextureView accumulated) {
    try (var composited = acquire(target.getColorTexture().getFormat(), null)) {
      draw(depthBounds, transmittance, composited.texture, accumulated);
    }
  }

  private void draw(GpuTextureView depthBounds, List<GpuTextureView> transmittance,
      RenderTarget composited, GpuTextureView accumulated) {
    composited.copyColorFrom(target);
    var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    try (var pass = OitWavePipelines.colorPass(target)) {
      pass.setUniform("OpaqueColor", opaque.texture.getColorTextureView(), linear);
      pass.setUniform("OpaqueDepth", opaque.texture.getDepthTextureView(), nearest);
      pass.setUniform("CompositedColor", composited.getColorTextureView(), linear);
      pass.setUniform("DepthBoundsSampler", depthBounds, nearest);
      for (int i = 0; i < transmittance.size(); i++)
        pass.setUniform(OitWavePipelines.TRANSMITTANCE + i, transmittance.get(i), nearest);
      boolean layered = layers != null && layers.complete();
      if (layered) {
        pass.setUniform("PortalWaveDepth", layers.waveDepth(), nearest);
        pass.setUniform("PortalForeground", layers.foreground(), nearest);
        pass.setUniform("PortalAccumulated", accumulated, nearest);
      }
      OitWavePipelines.draw(waves, OitWavePipelines.composite(layered, target), pass);
    }
  }

  private Target acquire(GpuFormat color, TextureProperties depth) {
    var descriptor = new RenderTargetDescriptor(target.width, target.height,
        new TextureProperties(null, color), depth);
    return new Target(resources, descriptor, resources.acquire(descriptor));
  }

  private record Target(GraphicsResourceAllocator resources, RenderTargetDescriptor descriptor,
      RenderTarget texture) implements AutoCloseable {
    @Override
    public void close() {
      resources.release(descriptor, texture);
    }
  }

  @Override
  public void close() {
    try {
      if (layers != null) layers.close();
    } finally {
      opaque.close();
    }
  }
}
