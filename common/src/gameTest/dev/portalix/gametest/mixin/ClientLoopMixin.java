package dev.portalix.gametest.mixin;

import dev.portalix.gametest.GameTestRunner;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class ClientLoopMixin {
  @Inject(method = "tick", at = @At("HEAD"))
  private void gameTestInput(CallbackInfo ci) {
    GameTestRunner.beforeTick((Minecraft) (Object) this);
  }

  @Inject(method = "tick", at = @At("RETURN"))
  private void gameTestTick(CallbackInfo ci) {
    GameTestRunner.afterTick((Minecraft) (Object) this);
  }
}
