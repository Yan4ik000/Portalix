package dev.portalix.gametest.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MouseHandler.class, priority = 2000)
abstract class MouseMixin {
  @Inject(method = {"onButton", "onMove", "onScroll", "onDrop"}, at = @At("HEAD"), cancellable = true, require = 4)
  private void discardMouseEvent(CallbackInfo ci) {
    ci.cancel();
  }
}
