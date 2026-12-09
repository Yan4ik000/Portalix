package dev.portalix.client.mixin.compat.asyncparticles;

import static dev.portalix.client.compat.asyncparticles.AsyncParticlesCompatibility.BEGIN_FRAME;
import static dev.portalix.client.compat.asyncparticles.AsyncParticlesCompatibility.COMPUTE;

import dev.portalix.client.portal.scene.PortalSceneManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {
    "fabric.fun.qu_an.minecraft.asyncparticles.client.core.particle.gpu_acceleration.GpuParticleBehavior",
    "neoforge.fun.qu_an.minecraft.asyncparticles.client.core.particle.gpu_acceleration.GpuParticleBehavior"
}, remap = false)
abstract class AsyncParticleGpuPassMixin {
  @Inject(method = {BEGIN_FRAME, COMPUTE}, at = @At("HEAD"), cancellable = true, require = 2)
  private void portalix$keepPrimaryGpuState(CallbackInfo callback) {
    if (PortalSceneManager.isPortalView()) callback.cancel();
  }

  @Inject(method = "ensureComputeReady", at = @At("HEAD"), cancellable = true)
  private void portalix$skipPrimaryGpuResult(CallbackInfoReturnable<?> callback) {
    if (PortalSceneManager.isPortalView()) callback.setReturnValue(null);
  }
}
