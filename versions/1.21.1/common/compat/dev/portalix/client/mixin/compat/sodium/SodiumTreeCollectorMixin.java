package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.portal.scene.PortalSceneManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.lists.TreeSectionCollector", remap = false)
abstract class SodiumTreeCollectorMixin {
  // Octree traversal starts at the exit. Ask Sodium to sort the resulting lists from the eye.
  @ModifyReturnValue(method = "orderIsSorted", at = @At("RETURN"))
  private boolean portalix$sort(boolean sorted) {
    return sorted && (!PortalSceneManager.limitedTerrain() || IrisShaders.shadowPass());
  }
}
