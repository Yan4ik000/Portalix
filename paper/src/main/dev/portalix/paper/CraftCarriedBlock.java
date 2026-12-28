package dev.portalix.paper;

import dev.portalix.carry.CarriedBlock;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.entity.CraftEntity;

public final class CraftCarriedBlock extends CraftEntity {
  public CraftCarriedBlock(CraftServer server, CarriedBlock block) {
    super(server, block);
  }
}
