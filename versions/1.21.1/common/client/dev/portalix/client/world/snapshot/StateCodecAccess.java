package dev.portalix.client.world.snapshot;

import com.mojang.serialization.MapCodec;

public interface StateCodecAccess {
  MapCodec<?> portalix$stateCodec();

  void portalix$stateCodec(MapCodec<?> codec);
}
