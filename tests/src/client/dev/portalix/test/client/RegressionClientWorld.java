package dev.portalix.test.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;

final class RegressionClientWorld {
  private RegressionClientWorld() {}

  static LevelSettings settings(String world) {
    return new LevelSettings(world, GameType.CREATIVE,
        new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, true), true,
        WorldDataConfiguration.DEFAULT);
  }

  static boolean focused(Minecraft client) {
    return client.getWindow().isFocused();
  }
}
