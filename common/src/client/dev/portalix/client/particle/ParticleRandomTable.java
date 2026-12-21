package dev.portalix.client.particle;

import dev.portalix.resource.ModAssetLoader;
import java.io.DataInputStream;
import java.io.IOException;

final class ParticleRandomTable {
  private static final float[] VALUES = load();

  private ParticleRandomTable() {}

  static float value(int index) {
    return VALUES[index & 4095];
  }

  private static float[] load() {
    try (var input =
        new DataInputStream(
            ModAssetLoader.open("/assets/portalix/effects/projectile_random.bin"))) {
      float[] values = new float[4096];
      for (int i = 0; i < values.length; i++) values[i] = input.readFloat();
      return values;
    } catch (IOException exception) {
      throw new IllegalStateException("Cannot load particle random table", exception);
    }
  }
}
