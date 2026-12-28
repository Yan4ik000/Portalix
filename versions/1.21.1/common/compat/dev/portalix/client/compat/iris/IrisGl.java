package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.platform.GlStateManager;

public final class IrisGl {
  public static final String STATE_MANAGER = "Lcom/mojang/blaze3d/platform/GlStateManager;";

  private IrisGl() {}

  static void deleteTexture(int texture) {
    GlStateManager._deleteTexture(texture);
  }

  static void deleteProgram(int program) {
    GlStateManager.glDeleteProgram(program);
  }

  static void deleteShader(int shader) {
    GlStateManager.glDeleteShader(shader);
  }
}
