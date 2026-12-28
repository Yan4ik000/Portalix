package dev.portalix.gametest.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;

final class BlockDropRule {
  private BlockDropRule() {}

  static boolean set(ServerLevel level, boolean enabled) {
    var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
    boolean previous = rule.get();
    rule.set(enabled, level.getServer());
    return previous;
  }
}
