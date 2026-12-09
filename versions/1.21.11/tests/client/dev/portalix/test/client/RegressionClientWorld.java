package dev.portalix.test.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;

final class RegressionClientWorld {
  private RegressionClientWorld() {}

  static LevelSettings settings(String world) {
    var configuration = WorldDataConfiguration.DEFAULT;
    return new LevelSettings(world, GameType.CREATIVE, false, Difficulty.NORMAL, true,
        new GameRules(configuration.enabledFeatures()), configuration);
  }

  static boolean focused(Minecraft client) {
    return client.isWindowActive();
  }
}
