package dev.portalix.client.mixin.compat.iris;

import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.apiimpl.IrisApiV0Impl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = IrisApiV0Impl.class, remap = false)
abstract class IrisShadowPassContextMixin {
  @Inject(method = "isRenderingShadowPass()Z", at = @At("HEAD"), cancellable = true)
  private void portalix$renderThreadShadowPass(CallbackInfoReturnable<Boolean> callback) {
    // Native server constructors also query ItemStack.hasFoil while the client renders shadows.
    if (!RenderSystem.isOnRenderThread()) callback.setReturnValue(false);
  }
}
