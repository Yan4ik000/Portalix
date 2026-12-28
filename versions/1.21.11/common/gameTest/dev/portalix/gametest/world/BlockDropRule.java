package dev.portalix.gametest.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;

final class BlockDropRule {
  private BlockDropRule() {}

  static boolean set(ServerLevel level, boolean enabled) {
    var rules = level.getGameRules();
    boolean previous = rules.get(GameRules.BLOCK_DROPS);
    rules.set(GameRules.BLOCK_DROPS, enabled, level.getServer());
    return previous;
  }
}
