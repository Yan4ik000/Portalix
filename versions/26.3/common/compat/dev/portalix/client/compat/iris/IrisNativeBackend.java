package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.client.compat.RenderScope;
import dev.portalix.client.compat.ShaderBackend;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.gl.texture.ShaderDataType;
import net.irisshaders.iris.vertices.ImmediateState;
import net.minecraft.client.Minecraft;

public final class IrisNativeBackend extends IrisShaderBackend implements ShaderBackend.Native {
  public interface EffectOutput extends IrisScenePipeline {
    int portalix$effectColorIndex();
  }

  private record Attachments(GpuTextureView color, GpuTextureView depth, ShaderDataType type) {
    static Attachments current() {
      if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline iris)
          || !iris.shouldOverrideShaders()) return null;
      var output = (EffectOutput) iris;
      var targets = output.portalix$targets();
      int index = output.portalix$effectColorIndex();
      var image = targets.getOrCreate(index);
      boolean flipped = iris.getWorldTargets().getFlippedBuffers(iris.getWorldTargetPhase()).contains(index);
      return new Attachments(image.getTextureView(flipped, false), targets.getDepthTextureView(0),
          image.getInternalFormat().getShaderDataType());
    }
  }

  private static final class Target extends RenderTarget {
    Target(Attachments pair) {
      super("Iris world effects", pair.color.texture().getFormat(), pair.depth.texture().getFormat());
      colorTextureView = pair.color;
      depthTextureView = pair.depth;
      colorTexture = pair.color.texture();
      depthTexture = pair.depth.texture();
      width = pair.color.getWidth(0);
      height = pair.color.getHeight(0);
    }
  }

  @Override
  public boolean supportsColorEffects() {
    if (ImmediateState.bypass || IrisEffectTarget.current() != null) return true;
    var pair = Attachments.current();
    if (pair == null) return true;
    return pair.type == ShaderDataType.FLOAT
        && pair.color.getWidth(0) == pair.depth.getWidth(0)
        && pair.color.getHeight(0) == pair.depth.getHeight(0);
  }

  @Override
  public RenderScope beginEffect() {
    if (!active() || ImmediateState.bypass) return null;
    if (IrisEffectTarget.current() != null) return new IrisEffectScope(null);
    var pair = Attachments.current();
    return new IrisEffectScope(pair == null ? Minecraft.getInstance().gameRenderer.mainRenderTarget() : new Target(pair));
  }

  @Override
  public void clearEffects() {
    clearTerrainFallbacks();
  }

  @Override
  public void endFrame() {}
}
