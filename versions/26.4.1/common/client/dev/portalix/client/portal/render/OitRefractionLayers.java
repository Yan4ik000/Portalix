package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.RenderTargetDescriptor.TextureProperties;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor.Attachment;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.joml.Vector4f;

public final class OitRefractionLayers implements AutoCloseable {
  private static final GpuFormat FOREGROUND_FORMAT = GpuFormat.RGBA16_FLOAT;
  private static final RenderPassLayout LAYOUT = createLayout();
  private final GpuTextureView opaqueDepth;
  private final GraphicsResourceAllocator resources;
  private final RenderTargetDescriptor foregroundDescriptor;
  private final RenderTargetDescriptor depthDescriptor;
  private final RenderTarget foreground;
  private final RenderTarget waveDepth;
  private boolean complete = true;

  // The attachment indices are part of the GLSL interface. Keep every vanilla
  // index (including unbound input slots) and extend accumulation only.
  private static RenderPassLayout createLayout() {
    var builder = RenderPassLayout.builder("Portal OIT");
    var attachments = RenderPassLayouts.OIT.attachmentFormats().stream().map(builder::withAttachment).toList();
    var foreground = builder.withAttachment(FOREGROUND_FORMAT);
    for (var stage : RenderPassLayouts.OIT.subpasses()) {
      var pass = builder.withSubpass(stage.name());
      for (int index : stage.inputAttachments())
        pass.withInputAttachment(index == RenderPassLayout.ATTACHMENT_UNUSED ? null : attachments.get(index));
      for (int index : stage.colorAttachments())
        pass.withColorAttachment(index == RenderPassLayout.ATTACHMENT_UNUSED ? null : attachments.get(index));
      if (stage == RenderPassLayouts.OIT_ACCUMULATE_SUBPASS) pass.withColorAttachment(foreground);
      int depth = stage.depthStencilAttachment();
      if (depth != RenderPassLayout.ATTACHMENT_UNUSED) pass.withDepthAttachment(attachments.get(depth));
    }
    return builder.build();
  }

  public static RenderPassLayout.Subpass subpass(RenderPassLayout.Subpass ordinary) {
    return LAYOUT.subpass(ordinary.index());
  }

  public static boolean captures(RenderPassLayout.Subpass subpass) {
    return subpass == subpass(RenderPassLayouts.OIT_ACCUMULATE_SUBPASS);
  }

  static OitRefractionLayers create(GraphicsResourceAllocator resources, RenderTarget opaque) {
    return new OitRefractionLayers(resources, opaque.width, opaque.height, opaque.getDepthTextureView());
  }

  private OitRefractionLayers(GraphicsResourceAllocator resources, int width, int height, GpuTextureView opaqueDepth) {
    this.opaqueDepth = opaqueDepth;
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

  public static RenderPassDescriptor store(RenderPassDescriptor original, OitRefractionLayers layers) {
    if (layers == null && PortalLevelDraws.oitLightBounds() == null) return original;
    var attachments = new ArrayList<>(original.attachments());
    // The accumulation pass reads precisely the culled depth bounds and bins
    // we need later for lighting. Don't store unrelated temporary attachments.
    for (int index : RenderPassLayouts.OIT_ACCUMULATE_SUBPASS.inputAttachments())
      if (index != RenderPassLayout.ATTACHMENT_UNUSED) store(attachments, index);
    if (layers != null) {
      store(attachments, RenderPassLayouts.OIT_ACCUMULATE_SUBPASS.colorAttachments().getByte(0));
      attachments.add(new Attachment(layers.foreground(), true, true, null));
    }
    return new RenderPassDescriptor(original.label(), layers == null ? original.layout() : LAYOUT,
        attachments, original.renderArea());
  }

  private static void store(List<Attachment> attachments, int index) {
    var a = attachments.get(index);
    if (!a.store()) attachments.set(index, new Attachment(a.textureView(), a.load(), true, a.clearValue()));
  }

  public static void render(LevelTargetBundle targets, Runnable render) {
    PortalLevelDraws.drawSolid();
    PortalLevelDraws.drawBeforeOit();
    var layers = PortalLevelDraws.refractionLayers();
    var region = PortalLevelDraws.oitLightBounds();
    if (region == null) {
      render.run();
    } else if (layers != null) {
      render.run();
      PortalLevelDraws.drawOitLight(targets, layers.opaqueDepth);
    } else {
      // The final subpass writes the nearest transparent depth. Keep the opaque
      // test for additive particles, even in frames with no refraction wave.
      var main = targets.main.get();
      var allocator = PortalLevelDraws.resources();
      var descriptor = new RenderTargetDescriptor(main.width, main.height, null,
          new TextureProperties(null, main.getDepthTexture().getFormat()));
      var opaque = allocator.acquire(descriptor);
      try {
        PortalBackgroundCopy.copy(RenderSystem.getDevice().createCommandEncoder(), main.getDepthTexture(),
            opaque.getDepthTexture(), region.x(), region.y(), region.width(), region.height());
        render.run();
        PortalLevelDraws.drawOitLight(targets, opaque.getDepthTextureView());
      } finally {
        allocator.release(descriptor, opaque);
      }
    }
    PortalLevelDraws.drawOitRefraction(targets);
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
