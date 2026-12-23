package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumPortalFrustum;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.RenderListProvider;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(value = RenderListProvider.class, remap = false)
interface SodiumRenderListOrderMixin {
  @ModifyVariable(method = "createRenderLists", at = @At("HEAD"), argsOnly = true)
  private Viewport portalix$eyeOrder(Viewport viewport) {
    return SodiumPortalFrustum.drawViewport(viewport);
  }
}
