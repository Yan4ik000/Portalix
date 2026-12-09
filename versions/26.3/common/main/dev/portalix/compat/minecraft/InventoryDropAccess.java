package dev.portalix.compat.minecraft;

import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class InventoryDropAccess {
  private InventoryDropAccess() {}

  public static void dropOverflow(Player player, ItemStack stack) {
    player.drop(stack, false, Prediction.SERVER_ONLY);
  }
}
