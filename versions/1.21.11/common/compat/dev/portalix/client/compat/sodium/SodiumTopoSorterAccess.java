package dev.portalix.client.compat.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;

public interface SodiumTopoSorterAccess {
  State portalix$state();

  void portalix$state(DynamicData source, State state, boolean crossedPlane);

  record State(boolean planes, boolean distance, int failures) {}
}
