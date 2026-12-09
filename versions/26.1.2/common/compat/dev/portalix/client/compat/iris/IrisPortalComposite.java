package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import dev.portalix.client.compat.ShaderBackend.PortalDepthTextures;
import dev.portalix.client.mixin.compat.iris.IrisRenderingPipelineAccessor;
import dev.portalix.compat.java.ScopedValue;
import java.util.ArrayList;
import java.util.List;
import net.irisshaders.iris.Iris;
import net.minecraft.client.renderer.rendertype.RenderSetup.TextureAndSampler;

public final class IrisPortalComposite {
  private static final ScopedValue<Frame> renderFrame = ScopedValue.newInstance();
  private static IrisRenderingPipelineAccessor handPipeline;
  private static GpuTextureView worldDepth;
  private static GpuTextureView handDepth;

  private IrisPortalComposite() {}

  private static final class Frame {
    final List<Runnable> surfaces = new ArrayList<>();
    final List<ByteBufferBuilder> deferredBuffers = new ArrayList<>();
    boolean composited;
  }

  public static void renderLevel(Runnable render) {
    // Draws borrow staged geometry from this invocation of LevelRenderer.render.
    var frame = new Frame();
    try {
      ScopedValue.where(renderFrame, frame).run(render);
    } finally {
      frame.deferredBuffers.forEach(ByteBufferBuilder::close);
    }
  }

  public static void trackDeferred(ByteBufferBuilder buffers) {
    renderFrame.get().deferredBuffers.add(buffers);
  }

  public static PortalDepthTextures portalDepthTextures() {
    var pipeline = (IrisRenderingPipelineAccessor) Iris.getPipelineManager().getPipelineNullable();
    var targets = pipeline.portalix$targets();
    var world = targets.getDepthTextureNoHand();
    var hand = targets.getDepthTextureNoTranslucents();
    if (worldDepth == null || worldDepth.texture() != world || handDepth.texture() != hand) {
      closeDepth();
      worldDepth = RenderSystem.getDevice().createTextureView(world);
      handDepth = RenderSystem.getDevice().createTextureView(hand);
      handPipeline = pipeline;
    }
    var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    return new PortalDepthTextures(
        new TextureAndSampler(worldDepth, sampler),
        new TextureAndSampler(handDepth, sampler));
  }

  private static void closeDepth() {
    if (worldDepth != null) worldDepth.close();
    if (handDepth != null) handDepth.close();
    worldDepth = null;
    handDepth = null;
    handPipeline = null;
  }

  public static void release(IrisRenderingPipelineAccessor pipeline) {
    if (handPipeline == pipeline) closeDepth();
  }

  public static void submit(Runnable draw) {
    var frame = renderFrame.isBound() ? renderFrame.get() : null;
    if (frame != null && !frame.composited && IrisShaders.active()) frame.surfaces.add(draw);
    else draw.run();
  }

  public static void finish() {
    var frame = renderFrame.get();
    frame.composited = true;
    frame.surfaces.forEach(Runnable::run);
  }

  public static void clear() {
    closeDepth();
  }
}
