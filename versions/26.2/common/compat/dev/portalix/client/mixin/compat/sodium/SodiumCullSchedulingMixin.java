package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.sodium.SodiumCullRequest;
import dev.portalix.client.compat.sodium.SodiumCullScheduling;
import dev.portalix.client.compat.sodium.SodiumViewCulling;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumCullSchedulingMixin implements SodiumCullScheduling {
  @Shadow private int frame;

  @Shadow
  private float getRenderDistance() {
    throw new AssertionError();
  }

  @Shadow
  private void scheduleAsyncWork(Viewport viewport, FogParameters fog, boolean culling) {
    throw new AssertionError();
  }

  @Override
  public void portalix$submitCull(SodiumCullRequest request) {
    scheduleAsyncWork(request.viewport(), request.fog(), request.culling());
  }

  @WrapMethod(method = "scheduleAsyncWork")
  private void portalix$sharedCullQueue(
      Viewport viewport, FogParameters fog, boolean culling, Operation<Void> original) {
    ((SodiumViewCulling) this).portalix$scheduleCull(
        new SodiumCullRequest(viewport, fog, culling, frame, getRenderDistance()),
        request -> original.call(request.viewport(), request.fog(), request.culling()));
  }

  @Inject(method = "prepareRenderTrees", at = @At("HEAD"))
  private void portalix$retainCullDestinations(
      Viewport viewport, FogParameters fog, boolean culling, CallbackInfo ci) {
    ((SodiumViewCulling) this).portalix$retainDestinations(viewport, culling);
  }
}
