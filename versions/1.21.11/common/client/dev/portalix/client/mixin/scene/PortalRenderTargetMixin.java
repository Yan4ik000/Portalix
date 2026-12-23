package dev.portalix.client.mixin.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class PortalRenderTargetMixin {
  // 1.21.11 caches the target before rendering. Crossing can exchange it during render.
  @ModifyVariable(method = "runTick", ordinal = 0, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V",
      shift = At.Shift.AFTER))
  private RenderTarget portalix$presentCameraTarget(RenderTarget beforeRender) {
    return ((Minecraft) (Object) this).getMainRenderTarget();
  }

  @Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
  private void portalix$target(CallbackInfoReturnable<RenderTarget> cir) {
    RenderTarget target = PortalSceneManager.target();
    if (target != null) cir.setReturnValue(target);
  }
}
