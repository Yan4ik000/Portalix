package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.RenderScope;
import dev.portalix.client.compat.minecraft.FramebufferState;
import net.minecraft.client.Minecraft;

public interface IrisTargetHistory {
  String SHADOW_CLEARS_END =
      "Lnet/minecraft/client/Minecraft;getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;";
  String BIND_MAIN_TARGET = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V";

  void portalix$invalidateHistory();
  boolean portalix$consumeSetupReset();
  void portalix$exchangeView();

  static RenderScope preserveFramebuffer() {
    return new FramebufferState()::close;
  }

  static void bindMainTarget() {
    Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
  }
}
