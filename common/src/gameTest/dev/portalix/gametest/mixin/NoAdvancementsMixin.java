package dev.portalix.gametest.mixin;

import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
abstract class NoAdvancementsMixin {
  @Inject(method = "award", at = @At("HEAD"), cancellable = true)
  private void suppressAwards(CallbackInfoReturnable<Boolean> ci) {
    ci.setReturnValue(false);
  }
}
