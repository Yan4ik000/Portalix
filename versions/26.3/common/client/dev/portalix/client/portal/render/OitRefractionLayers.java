package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.RenderTargetDescriptor.TextureProperties;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import java.util.Optional;
import org.joml.Vector4f;

public final class OitRefractionLayers implements AutoCloseable {
  static final GpuFormat FOREGROUND_FORMAT = GpuFormat.RGBA16_FLOAT;

  private final GraphicsResourceAllocator resources;
  private final RenderTargetDescriptor foregroundDescriptor;
  private final RenderTargetDescriptor depthDescriptor;
  private final RenderTarget foreground;
  private final RenderTarget waveDepth;
  private boolean complete = true;

  public static boolean supported() {
    return RenderSystem.getDevice().getDeviceInfo().limits().maxColorAttachments() >= 2;
  }

  static OitRefractionLayers create(GraphicsResourceAllocator resources, RenderTarget opaque) {
    return supported() ? new OitRefractionLayers(resources, opaque.width, opaque.height) : null;
  }

  private OitRefractionLayers(GraphicsResourceAllocator resources, int width, int height) {
    this.resources = resources;
    foregroundDescriptor = new RenderTargetDescriptor(width, height,
        new TextureProperties(new Vector4f(), FOREGROUND_FORMAT), null);
    depthDescriptor = new RenderTargetDescriptor(width, height, null, TextureProperties.DEFAULT_DEPTH);
    foreground = resources.acquire(foregroundDescriptor);
    try {
      waveDepth = resources.acquire(depthDescriptor);
    } catch (RuntimeException | Error failure) {
      resources.release(foregroundDescriptor, foreground);
      throw failure;
    }
  }

  public GpuTextureView foreground() {
    return foreground.getColorTextureView();
  }

  public GpuTextureView waveDepth() {
    return waveDepth.getDepthTextureView();
  }

  public boolean complete() {
    return complete;
  }

  public void markIncomplete() {
    complete = false;
  }

  public RenderPassDescriptor accumulate(RenderPassDescriptor original) {
    return new RenderPassDescriptor(original.label(), List.of(original.colorAttachments().getFirst(),
        new RenderPassDescriptor.Attachment<>(foreground(), Optional.empty())),
        original.depthAttachment(), original.renderArea());
  }

  @Override
  public void close() {
    try {
      resources.release(depthDescriptor, waveDepth);
    } finally {
      resources.release(foregroundDescriptor, foreground);
    }
  }
}
