package dev.portalix.client.mixin.compat.sodium.v090;

import dev.portalix.client.compat.sodium.SodiumViewSorting;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.CombinedCameraPos;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicSorter;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = DynamicData.class, remap = false)
abstract class SodiumViewSortingMixin implements SodiumViewSorting {
  @Override
  public DynamicSorter portalix$newViewSorter() {
    return ((DynamicData) (Object) this).getSorter();
  }

  @Override
  public void portalix$writeView(DynamicSorter sorter, CombinedCameraPos camera) {
    sorter.writeIndexBuffer(camera, false);
  }
}
