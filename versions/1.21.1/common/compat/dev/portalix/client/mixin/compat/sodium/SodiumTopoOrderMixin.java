package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicTopoData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DynamicTopoData.class, remap = false)
abstract class SodiumTopoOrderMixin {
  // A direct trigger describes movement of the primary camera. A new eye must first try
  // topological sorting when available, while retaining Sodium's distance-only fallback.
  @ModifyExpressionValue(method = "getSorter", at = @At(value = "FIELD", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/DynamicTopoData;pendingTriggerIsDirect:Z"),
      allow = 1)
  private boolean portalix$direct(boolean direct) {
    return direct && !SodiumPortalIndices.selectingOrder();
  }
}
