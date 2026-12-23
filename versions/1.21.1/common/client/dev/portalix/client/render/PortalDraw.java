package dev.portalix.client.render;

import static org.lwjgl.opengl.GL33C.*;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.compat.iris.IrisShaders;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

/** Isolate direct OpenGL work from Blaze3D's cached state and Iris' current program.
 * Use one scope per pass, not per mesh. */
public final class PortalDraw implements AutoCloseable {
  private final int program = glGetInteger(GL_CURRENT_PROGRAM);
  private final int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
  private final int array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
  private final int buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
  private final int framebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
  private final boolean depthTest = glIsEnabled(GL_DEPTH_TEST);
  private final boolean cull = glIsEnabled(GL_CULL_FACE);
  private final boolean blend = glIsEnabled(GL_BLEND);
  private final boolean depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
  private final int depthFunction = glGetInteger(GL_DEPTH_FUNC);
  private final int sourceRgb = glGetInteger(GL_BLEND_SRC_RGB);
  private final int destRgb = glGetInteger(GL_BLEND_DST_RGB);
  private final int sourceAlpha = glGetInteger(GL_BLEND_SRC_ALPHA);
  private final int destAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
  private final int equationRgb = glGetInteger(GL_BLEND_EQUATION_RGB);
  private final int equationAlpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
  private final boolean[] write = new boolean[4];
  private final int[] textures = new int[6];
  private final int[] samplers = new int[6];
  private int bound;
  private static int clamp;
  private static int repeat;
  private static VertexBuffer immediate;
  private static final ByteBufferBuilder STORAGE = new ByteBufferBuilder(4096);

  public PortalDraw() {
    try (var stack = MemoryStack.stackPush()) {
      var mask = stack.malloc(4);
      glGetBooleanv(GL_COLOR_WRITEMASK, mask);
      for (int i = 0; i < 4; i++) write[i] = mask.get(i) != 0;
    }
    glDisable(GL_CULL_FACE);
    glEnable(GL_DEPTH_TEST);
    glDepthFunc(GL_LEQUAL);
    glDepthMask(false);
    glEnable(GL_BLEND);
    glColorMask(true, true, true, true);
    glBlendEquation(GL_FUNC_ADD);
    glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
  }

  public static PortalDraw world() {
    var pass = new PortalDraw();
    // In Fabulous, RenderTarget.copyDepthFrom unbinds the framebuffer before translucency.
    if (!IrisShaders.active())
      glBindFramebuffer(GL_DRAW_FRAMEBUFFER, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
    return pass;
  }

  private static boolean hasSamplers() {
    var gl = GL.getCapabilities();
    return gl.OpenGL33 || gl.GL_ARB_sampler_objects;
  }

  private static int sampler(int wrap) {
    int id = glGenSamplers();
    glSamplerParameteri(id, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glSamplerParameteri(id, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glSamplerParameteri(id, GL_TEXTURE_WRAP_S, wrap);
    glSamplerParameteri(id, GL_TEXTURE_WRAP_T, wrap);
    return id;
  }

  public void bind(int unit, int texture) {
    glActiveTexture(GL_TEXTURE0 + unit);
    if ((bound & (1 << unit)) == 0) {
      bound |= 1 << unit;
      textures[unit] = glGetInteger(GL_TEXTURE_BINDING_2D);
      if (hasSamplers()) samplers[unit] = glGetInteger(GL_SAMPLER_BINDING);
    }
    if (hasSamplers()) glBindSampler(unit, 0);
    glBindTexture(GL_TEXTURE_2D, texture);
  }

  public void texture(PortalShader shader, String name, int unit, int texture) {
    bind(unit, texture);
    glUniform1i(shader.uniform(name), unit);
  }

  public void linear(PortalShader shader, String name, int unit, int texture, boolean tile) {
    texture(shader, name, unit, texture);
    if (!hasSamplers()) return;
    if (clamp == 0) clamp = sampler(GL_CLAMP_TO_EDGE);
    if (repeat == 0) repeat = sampler(GL_REPEAT);
    glBindSampler(unit, tile ? repeat : clamp);
  }

  public static void draw(VertexFormat.Mode mode, Consumer<VertexConsumer> writer) {
    if (immediate == null) immediate = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    var builder = new BufferBuilder(STORAGE, mode, DefaultVertexFormat.POSITION_TEX_COLOR);
    writer.accept(builder);
    var mesh = builder.build();
    if (mesh == null) return;
    immediate.bind();
    immediate.upload(mesh);
    immediate.draw();
  }

  public static void warmup() {
    if (immediate == null) immediate = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    if (hasSamplers()) {
      if (clamp == 0) clamp = sampler(GL_CLAMP_TO_EDGE);
      if (repeat == 0) repeat = sampler(GL_REPEAT);
    }
  }

  public static void clear() {
    if (immediate != null) immediate.close();
    immediate = null;
    if (clamp != 0) glDeleteSamplers(clamp);
    if (repeat != 0) glDeleteSamplers(repeat);
    clamp = repeat = 0;
  }

  @Override
  public void close() {
    for (int i = 0; i < textures.length; i++) {
      if ((bound & (1 << i)) == 0) continue;
      glActiveTexture(GL_TEXTURE0 + i);
      glBindTexture(GL_TEXTURE_2D, textures[i]);
      if (hasSamplers()) glBindSampler(i, samplers[i]);
    }
    glActiveTexture(activeTexture);
    // Drop the temporary buffer from both BufferUploader and Iris' saved-binding tracker.
    VertexBuffer.unbind();
    if (array != 0) glBindVertexArray(array);
    glBindBuffer(GL_ARRAY_BUFFER, buffer);
    glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
    glUseProgram(program);
    glBlendEquationSeparate(equationRgb, equationAlpha);
    glBlendFuncSeparate(sourceRgb, destRgb, sourceAlpha, destAlpha);
    glColorMask(write[0], write[1], write[2], write[3]);
    glDepthMask(depthWrite);
    glDepthFunc(depthFunction);
    enable(GL_CULL_FACE, cull);
    enable(GL_DEPTH_TEST, depthTest);
    enable(GL_BLEND, blend);
  }

  public static void enable(int capability, boolean enabled) {
    if (enabled) glEnable(capability);
    else glDisable(capability);
  }
}
