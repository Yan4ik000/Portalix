package dev.portalix.gun;

import dev.portalix.PortalixMod;
import net.minecraft.world.entity.player.Player;

public final class GunPermissions {
  private GunPermissions() {}

  public static boolean canUse(Player player) {
    return player != null
        && player.isAlive()
        && !player.isSpectator()
        && PortalixMod.isHoldingPortalix(player);
  }

  public static boolean canCarry(Player player) {
    return canUse(player) && player.mayBuild();
  }
}
