package dev.portalix.gametest.gun;

import net.minecraft.client.resources.sounds.SoundInstance;

final class GunVersion {
  private GunVersion() {}

  static String id(SoundInstance sound) {
    return sound.getIdentifier().toString();
  }
}
