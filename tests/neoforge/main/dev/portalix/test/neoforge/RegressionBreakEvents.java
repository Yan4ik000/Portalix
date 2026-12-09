package dev.portalix.test.neoforge;

import dev.portalix.test.PlacementTestHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

final class RegressionBreakEvents {
  private RegressionBreakEvents() {}

  static void register() {
    NeoForge.EVENT_BUS.addListener((BreakBlockEvent event) -> {
      if (!PlacementTestHooks.beforeBreak(event.getPlayer(), event.getPos())) event.setCanceled(true);
    });
  }
}
