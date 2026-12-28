package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.sodium.SodiumCullRequest;
import dev.portalix.client.compat.sodium.SodiumCullScheduling;
import dev.portalix.client.compat.sodium.SodiumViewCulling;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumCameraCullSchedulingMixin implements SodiumCullScheduling {
  @Shadow private int frame;

  @Shadow
  private float getRenderDistance() {
    throw new AssertionError();
  }

  @Shadow
  private void scheduleAsyncWork(Camera camera, Viewport viewport, FogParameters fog, boolean spectator) {
    throw new AssertionError();
  }

  @Shadow
  private boolean shouldUseOcclusionCulling(Camera camera, boolean spectator) {
    throw new AssertionError();
  }

  @Override
  public void portalix$submitCull(SodiumCullRequest request) {
    // A queued viewport can belong to a different camera. Use the flag captured with its request.
    ((SodiumViewCulling) this).portalix$withCullRequest(request, () -> scheduleAsyncWork(
        MinecraftRenderAccess.camera(Minecraft.getInstance()), request.viewport(), request.fog(), false));
  }

  @WrapMethod(method = "scheduleAsyncWork")
  private void portalix$sharedCullQueue(
      Camera camera, Viewport viewport, FogParameters fog, boolean spectator, Operation<Void> original) {
    var culling = (SodiumViewCulling) this;
    var incoming = culling.portalix$currentCullRequest();
    if (incoming == null)
      incoming = new SodiumCullRequest(
          viewport, fog, shouldUseOcclusionCulling(camera, spectator), frame, getRenderDistance());
    culling.portalix$scheduleCull(incoming,
        request -> original.call(camera, request.viewport(), request.fog(), spectator));
  }

  @WrapOperation(method = "scheduleAsyncWork", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;shouldUseOcclusionCulling(Lnet/minecraft/client/Camera;Z)Z"))
  private boolean portalix$scheduledOcclusion(RenderSectionManager manager, Camera camera,
      boolean spectator, Operation<Boolean> original) {
    var request = ((SodiumViewCulling) this).portalix$currentCullRequest();
    return request == null ? original.call(manager, camera, spectator) : request.culling();
  }

  @Inject(method = "prepareRenderTrees", at = @At("HEAD"))
  private void portalix$retainCullDestinations(
      Camera camera, Viewport viewport, FogParameters fog, boolean spectator, CallbackInfo ci) {
    ((SodiumViewCulling) this).portalix$retainDestinations(viewport, shouldUseOcclusionCulling(camera, spectator));
  }
}
