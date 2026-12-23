package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.portalix.client.compat.RenderScope;
import dev.portalix.client.mixin.compat.iris.IrisRenderingPipelineAccessor;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.vertices.ImmediateState;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

public final class IrisEffectFramebuffer {
  private IrisEffectFramebuffer() {}

  private static GlFramebuffer current(IrisRenderingPipeline iris) {
    var access = (IrisRenderingPipelineAccessor) iris;
    return iris.isBeforeTranslucent
        ? access.portalix$beforeTranslucents() : access.portalix$afterTranslucents();
  }

  public static boolean supportsColorEffects() {
    if (ImmediateState.bypass || !(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline iris)
        || !iris.shouldOverrideShaders()) return true;
    var targets = ((IrisRenderingPipelineAccessor) iris).portalix$targets();
    int color = current(iris).getColorAttachment(0);
    for (int index = 0; index < targets.getRenderTargetCount(); index++) {
      var image = targets.get(index);
      if (image != null && (image.getMainTexture() == color || image.getAltTexture() == color))
        return !image.getInternalFormat().getPixelFormat().isInteger()
            && image.getWidth() == targets.getCurrentWidth() && image.getHeight() == targets.getCurrentHeight();
    }
    return false;
  }

  public static RenderScope begin() {
    if (ImmediateState.bypass || !(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline iris)
        || !iris.shouldOverrideShaders()) return null;
    // The gbuffer can carry normal/material outputs. Route effects to the color-only target.
    int previous = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
    current(iris).bindAsDrawBuffer();
    ImmediateState.bypass = true;
    return () -> {
      ImmediateState.bypass = false;
      GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, previous);
    };
  }
}
