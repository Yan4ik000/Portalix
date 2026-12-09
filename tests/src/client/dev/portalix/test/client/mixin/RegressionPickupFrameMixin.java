package dev.portalix.test.client.mixin;

import dev.portalix.test.client.PickupFrames;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.particle.ItemPickupParticleGroup$ParticleInstance")
abstract class RegressionPickupFrameMixin {
  @Inject(method = "<init>", at = @At("RETURN"))
  private void portalix$sample(EntityRenderState item, double x, double y, double z, CallbackInfo ci) {
    PickupFrames.sample(x, y, z);
  }
}
