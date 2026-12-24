package dev.portalix.gametest.movement.mixin;

import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import dev.portalix.gametest.movement.CameraTrace;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortalEntityScenes.class, remap = false)
abstract class SceneSamples {
  @Inject(method = "slices", at = @At("RETURN"))
  private static void playerSlices(Entity entity, CallbackInfoReturnable<List<PortalEntitySlice>> result) {
    if (entity == Minecraft.getInstance().player) CameraTrace.slices(result.getReturnValue());
  }

  @Inject(method = "endFrame", at = @At("HEAD"))
  private static void frame(CallbackInfo ci) {
    CameraTrace.frame();
  }
}
