package dev.portalix.client.mixin.feature;

import dev.portalix.client.render.PortalRenderQueue;
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SubmitNodeStorage.class)
abstract class PortalRenderLifecycleMixin {
  @Inject(method = "endFrame", at = @At("HEAD"))
  private void portalix$finishSubmissions(CallbackInfo ci) {
    for (var collection : ((SubmitNodeStorage) (Object) this).getSubmitsPerOrder().values()) {
      PortalRenderQueue.of(collection).clear();
    }
  }
}
