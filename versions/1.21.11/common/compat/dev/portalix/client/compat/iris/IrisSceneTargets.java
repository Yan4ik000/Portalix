package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.portalix.client.mixin.scene.MinecraftAccessor;
import net.irisshaders.iris.gl.image.GlImage;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.ARBClearTexture;

public final class IrisSceneTargets {
  public static final float CENTER_DEPTH_CLEAR = 1.0F;

  private IrisSceneTargets() {}

  public static RenderTarget primaryTarget() {
    return ((MinecraftAccessor) Minecraft.getInstance()).portalix$mainTarget();
  }

  public static void clearImage(GlImage image) {
    ARBClearTexture.glClearTexImage(
        image.getId(), 0, image.getFormat().getGlFormat(), image.getPixelType().getGlFormat(), (int[]) null);
  }

  static RenderTarget createPrewarmTarget() {
    return new TextureTarget(
        "Portal shader preparation", 1, 1, true);
  }
}
