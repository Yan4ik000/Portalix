package dev.portalix;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class TestLevel {
  // Level.OVERWORLD initializes game-event registries on newer Minecraft versions.
  public static final ResourceKey<Level> DIMENSION =
      ResourceKey.create(Registries.DIMENSION, PortalixMod.id("scenario"));

  private TestLevel() {}
}
