package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PostChain.class)
abstract class PortalPostChainMixin {
  @Shadow @Final private RenderTarget screenTarget;

  @WrapOperation(method = "resize", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;resize(IIZ)V"))
  private void portalix$sizeAttachment(RenderTarget attachment, int width, int height,
      boolean clearError, Operation<Void> original) {
    // PostChain has already allocated these targets at the scene size. LevelRenderer
    // passes the window size on init. Keep its projection update without reallocating
    // each attachment to the window and then back to the cropped scene.
    if (screenTarget == PortalSceneManager.target()) {
      var window = Minecraft.getInstance().getWindow();
      if (width == window.getWidth() && height == window.getHeight()) {
        width = screenTarget.width;
        height = screenTarget.height;
      }
      if (width == screenTarget.width && height == screenTarget.height
          && attachment.width == width && attachment.height == height) return;
    }
    original.call(attachment, width, height, clearError);
  }
}
