package dev.portalix.client.world.snapshot;

import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

public final class PaletteStorage {
  public static final int DIRECT_WRITERS = 4;

  private PaletteStorage() {}

  static <T> PalettedContainer<T> create(T value, Strategy<T> strategy, int bits) {
    return new PalettedContainer<>(value, strategy, bits);
  }
}
