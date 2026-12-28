package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.DedicatedTerrain;
import net.minecraft.client.multiplayer.ClientChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
abstract class ViewRadiusProbe {
  // Both a temporary radius and its restoration can arrive within the same tick.
  @Inject(method = "updateViewRadius", at = @At("HEAD"))
  private void course$radius(int radius, CallbackInfo ci) {
    DedicatedTerrain.radius(radius);
  }
}
