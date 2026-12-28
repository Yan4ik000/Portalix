package dev.portalix.client.portal.terrain;

import java.util.function.Supplier;

public interface TerrainStagingCapacityAccess {
  ScopedValue<Boolean> TERRAIN_ALLOCATION = ScopedValue.newInstance();

  static <T> T allocate(Supplier<T> factory) {
    return ScopedValue.where(TERRAIN_ALLOCATION, true).call(factory::get);
  }

  void portalix$ensureCapacity(int required);
}
