package dev.portalix.compat.minecraft;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

public final class ServerLevels {
  private ServerLevels() {}

  public static ServerLevel of(ServerPlayer player) {
    return player.level();
  }

  public static boolean canLoadChunks(ServerPlayer player) {
    return !player.isSpectator() || of(player).getGameRules().get(GameRules.SPECTATORS_GENERATE_CHUNKS);
  }

  public static String id(ResourceKey<Level> dimension) {
    return dimension.identifier().toString();
  }
}
