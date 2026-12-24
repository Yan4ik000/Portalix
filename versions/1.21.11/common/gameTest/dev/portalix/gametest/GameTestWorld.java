package dev.portalix.gametest;

import dev.portalix.client.compat.minecraft.GuiAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

final class GameTestWorld {
  static void create(Minecraft client, boolean terrain) {
    var settings = new LevelSettings("Portalix", GameType.CREATIVE,
        false, Difficulty.NORMAL, true, new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
    var preset = terrain ? WorldPresets.NORMAL : WorldPresets.FLAT;
    client.createWorldOpenFlows().createFreshLevel("Portalix", settings, new WorldOptions(2187L, terrain, false),
        provider -> provider.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions(),
        GuiAccess.screen(client));
  }
}
