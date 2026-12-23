package dev.portalix.compat.minecraft;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class ServerLevels {
  private ServerLevels() {}

  public static ServerLevel of(ServerPlayer player) {
    return player.serverLevel();
  }
}
