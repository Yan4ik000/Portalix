package dev.portalix.gametest.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class FrameLimitMixin {
  // This version reads the window limit directly and otherwise caps menus at 60.
  @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
  private void keepConfiguredLimit(CallbackInfoReturnable<Integer> ci) {
    ci.setReturnValue(((Minecraft) (Object) this).getWindow().getFramerateLimit());
  }
}
