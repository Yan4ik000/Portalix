package dev.portalix.gametest.world.mixin;

import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import dev.portalix.gametest.world.FlightFrames;
import java.util.List;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortalEntityScenes.class, remap = false)
abstract class ProjectileSamples {
  @Inject(method = "slices", at = @At("RETURN"))
  private static void projectileSlices(Entity entity, CallbackInfoReturnable<List<PortalEntitySlice>> result) {
    FlightFrames.slices(entity, result.getReturnValue());
  }

  @Inject(method = "endFrame", at = @At("RETURN"))
  private static void projectileFrame(CallbackInfo ci) {
    FlightFrames.endFrame();
  }
}
