package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

// RenderTarget creation clears its own viewport and unbinds the framebuffer. A newly
// prepared 1x1 target need not be rendered, so no later bind is guaranteed to restore either.
public final class FramebufferState implements AutoCloseable {
  private final int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
  private final int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
  private final int[] viewport = new int[4];

  public FramebufferState() {
    GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
  }

  @Override
  public void close() {
    GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, live(read));
    GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, live(draw));
    RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
  }

  private static int live(int id) {
    return id != 0 && GL30.glIsFramebuffer(id) ? id : 0;
  }
}
