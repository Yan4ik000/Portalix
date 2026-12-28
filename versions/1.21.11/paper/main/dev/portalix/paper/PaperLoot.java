package dev.portalix.paper;

import dev.portalix.item.PortalLoot;
import dev.portalix.paper.mixin.item.LootPoolsAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.storage.loot.LootTable;

public final class PaperLoot {
  private PaperLoot() {}

  public static void addAiModule(Resource resource, LootTable table) {
    if (resource.knownPackInfo().isEmpty()
        && resource.source().location().source() != PackSource.BUILT_IN) return;

    // Keep the decoded table and its metadata intact for Paper's registry listeners.
    var access = (LootPoolsAccessor) table;
    var pools = new ArrayList<>(access.portalix$pools());
    pools.add(PortalLoot.aiModulePool().build());
    access.portalix$pools(List.copyOf(pools));
  }
}
