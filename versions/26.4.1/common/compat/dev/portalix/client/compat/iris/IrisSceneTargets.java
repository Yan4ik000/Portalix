package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import net.minecraft.client.Minecraft;

final class IrisSceneTargets {
  private IrisSceneTargets() {}

  static RenderTarget createPrewarmTarget() {
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    return new TextureTarget(
        "Portal shader preparation", 1, 1, main.getColorTexture().getFormat(),
        main.getDepthTexture().getFormat());
  }
}
