package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.v08.SodiumPortalIndices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
abstract class SodiumPortalIndexLifetimeMixin {
  @Inject(method = "removeSection", at = @At("HEAD"))
  private void portalix$remove(RenderSection section, CallbackInfo callback) {
    SodiumPortalIndices.remove(section);
  }

  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$delete(CallbackInfo callback) {
    SodiumPortalIndices.remove((RenderRegion) (Object) this);
  }
}
