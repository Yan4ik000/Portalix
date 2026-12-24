package dev.portalix.gametest.mixin;

import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastComponent.class)
abstract class QuietToastsMixin {
  @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
  private void hideToasts(CallbackInfo ci) {
    ci.cancel();
  }
}
