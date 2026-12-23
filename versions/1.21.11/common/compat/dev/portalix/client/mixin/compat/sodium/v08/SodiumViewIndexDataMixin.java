package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.v08.SodiumPortalIndices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.TranslucentData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderSection.class, remap = false)
abstract class SodiumViewIndexDataMixin {
  @Inject(method = "setTranslucentData", at = @At("HEAD"))
  private void portalix$meshChanged(TranslucentData next, CallbackInfo callback) {
    var section = (RenderSection) (Object) this;
    if (section.getTranslucentData() != next) SodiumPortalIndices.remove(section);
  }
}
