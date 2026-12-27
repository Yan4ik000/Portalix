package dev.portalix.compat.minecraft;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;

public final class ServerLevels {
  private ServerLevels() {}

  public static ServerLevel of(ServerPlayer player) {
    return player.serverLevel();
  }

  public static boolean canLoadChunks(ServerPlayer player) {
    return !player.isSpectator() || of(player).getGameRules().getBoolean(GameRules.RULE_SPECTATORSGENERATECHUNKS);
  }

  public static String id(ResourceKey<Level> dimension) {
    return dimension.location().toString();
  }
}
