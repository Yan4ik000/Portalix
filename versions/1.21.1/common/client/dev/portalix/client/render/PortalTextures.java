package dev.portalix.client.render;

import static org.lwjgl.opengl.GL33C.*;

import dev.portalix.client.portal.render.PortalScreenRegion;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Scratch storage follows the bound target, including cropped portal and HDR shader-pack views. */
public final class PortalTextures {
  private record Size(int width, int height, int format) {}

  private static final Map<Size, PortalTextures> TARGETS = new HashMap<>();

  private final Size size;
  private final int background;
  private boolean used;
  private int light;
  private int framebuffer;

  private PortalTextures(PortalDraw draw, Size size) {
    this.size = size;
    background = texture(draw, size.format);
  }

  public static int id(ResourceLocation id) {
    return Minecraft.getInstance().getTextureManager().getTexture(id).getId();
  }

  public static PortalTextures current(PortalDraw draw) {
    draw.bind(0, attachment(GL_COLOR_ATTACHMENT0));
    int width = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH);
    int height = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
    int format = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT);
    var scratch = TARGETS.computeIfAbsent(new Size(width, height, format), key -> new PortalTextures(draw, key));
    scratch.used = true;
    return scratch;
  }

  private static int attachment(int attachment) {
    return glGetFramebufferAttachmentParameteri(
        GL_DRAW_FRAMEBUFFER, attachment, GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
  }

  private int texture(PortalDraw draw, int format) {
    int id = glGenTextures();
    draw.bind(0, id);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glTexImage2D(GL_TEXTURE_2D, 0, format, size.width, size.height, 0, GL_RGBA, GL_FLOAT, 0L);
    return id;
  }

  public int width() {
    return size.width;
  }

  public int height() {
    return size.height;
  }

  public int background() {
    return background;
  }

  public void copy(PortalDraw draw, PortalScreenRegion region) {
    int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
    glBindFramebuffer(GL_READ_FRAMEBUFFER, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
    try {
      draw.bind(0, background);
      glCopyTexSubImage2D(GL_TEXTURE_2D, 0, region.x(), region.y(),
          region.x(), region.y(), region.width(), region.height());
    } finally {
      glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
    }
  }

  public void light(PortalDraw draw, Runnable emit) {
    if (framebuffer == 0) {
      light = texture(draw, GL_RGBA16F);
      framebuffer = glGenFramebuffers();
    }
    int previous = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
    int depth = attachment(GL_DEPTH_ATTACHMENT);
    glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
    try {
      glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, light, 0);
      glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
      if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
        throw new IllegalStateException("Incomplete portal shot light framebuffer");
      glClearBufferfv(GL_COLOR, 0, new float[4]);
      emit.run();
    } finally {
      glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
      glBindFramebuffer(GL_DRAW_FRAMEBUFFER, previous);
    }
    var shader = PortalShader.Program.COMPOSITE.shader();
    shader.use();
    draw.texture(shader, "Background", 0, background);
    draw.texture(shader, "Light", 1, light);
    glDisable(GL_BLEND);
    glDisable(GL_DEPTH_TEST);
    glDrawArrays(GL_TRIANGLES, 0, 3);
  }

  private void close() {
    if (framebuffer != 0) glDeleteFramebuffers(framebuffer);
    if (light != 0) glDeleteTextures(light);
    glDeleteTextures(background);
  }

  public static void endFrame() {
    TARGETS.values().removeIf(target -> {
      if (target.used) {
        target.used = false;
        return false;
      }
      target.close();
      return true;
    });
  }

  public static void clear() {
    TARGETS.values().forEach(PortalTextures::close);
    TARGETS.clear();
  }
}
