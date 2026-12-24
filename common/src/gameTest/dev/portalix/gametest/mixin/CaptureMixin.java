package dev.portalix.gametest.mixin;

import dev.portalix.gametest.GameTestRunner;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class CaptureMixin {
  @Inject(method = "render", at = @At("HEAD"))
  private void positionCamera(CallbackInfo ci) {
    GameTestRunner.beforeFrame();
  }

  @Inject(method = "render", at = @At("RETURN"))
  private void gameTestFrame(CallbackInfo ci) {
    GameTestRunner.rendered();
  }
}
