package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.mixin.scene.GameRendererAccessor;
import net.irisshaders.iris.gl.image.GlImage;
import net.minecraft.client.Minecraft;

public final class IrisSceneTargets {
  public static final float CENTER_DEPTH_CLEAR = 0.0F;

  private IrisSceneTargets() {}

  public static RenderTarget primaryTarget() {
    return ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).portalix$mainTarget();
  }

  public static void clearImage(GlImage image) {
    image.clear();
  }

  static RenderTarget createPrewarmTarget() {
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    return new TextureTarget(
        "Portal shader preparation", 1, 1, main.getColorTexture().getFormat(),
        main.getDepthTexture().getFormat());
  }
}
