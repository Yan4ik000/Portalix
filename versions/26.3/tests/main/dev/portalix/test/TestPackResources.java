package dev.portalix.test;

import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;

final class TestPackResources {
  private TestPackResources() {}

  static List<PackResources> open(Pack pack) {
    return pack.open().toList();
  }
}
