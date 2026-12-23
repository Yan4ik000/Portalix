package dev.portalix.client.compat.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.CombinedCameraPos;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicSorter;

public interface SodiumViewSorting {
  DynamicSorter portalix$newViewSorter();
  void portalix$writeView(DynamicSorter sorter, CombinedCameraPos camera);
}
