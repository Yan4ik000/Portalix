package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import net.irisshaders.iris.mixinterface.RenderTargetInterface;
import net.minecraft.client.Minecraft;

public interface IrisTargetHistory {
  String SHADOW_CLEARS_END =
      "Lnet/irisshaders/iris/pbr/texture/PBRTextureManager;onNewFrame()V";
  String BIND_MAIN_TARGET = "Lcom/mojang/blaze3d/pipeline/RenderTarget;iris$bindFramebuffer()V";

  void portalix$invalidateHistory();
  boolean portalix$consumeSetupReset();

  static RenderScope preserveFramebuffer() {
    return null;
  }

  static void bindMainTarget() {
    ((RenderTargetInterface) MinecraftRenderAccess.mainTarget(Minecraft.getInstance()))
        .iris$bindFramebuffer();
  }
}
