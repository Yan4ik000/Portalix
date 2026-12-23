package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.SodiumInitialSort;
import dev.portalix.client.compat.sodium.v08.SodiumInitialSorterAccess;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.CombinedCameraPos;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicSorter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = DynamicSorter.class, remap = false)
abstract class SodiumSorterPlanesMixin implements SodiumInitialSorterAccess {
  @Unique private SodiumInitialSort portalix$initialSort;

  @Override
  public SodiumInitialSort portalix$initialSort() {
    return portalix$initialSort;
  }

  @Inject(method = "writeIndexBuffer", at = @At("RETURN"))
  private void portalix$captureInitial(CombinedCameraPos camera, boolean initial, CallbackInfo ci) {
    if (!initial) return;
    portalix$initialSort = SodiumInitialSort.capture((DynamicSorter) (Object) this, camera);
  }
}
