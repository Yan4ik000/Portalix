package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class ModelHud {
  // The vanilla F1 option also hides the first person model.
  @Inject(method = {"render", "extractRenderState"}, at = @At("HEAD"), cancellable = true, remap = false)
  private void course$hideHud(CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe != null && probe.hideHud) ci.cancel();
  }
}
