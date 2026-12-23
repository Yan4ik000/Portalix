package dev.portalix.compat.minecraft;

import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class InventoryAccess {
  private InventoryAccess() {}

  public static int selectedSlot(Player player) {
    return player.getInventory().getSelectedSlot();
  }

  public static void dropOverflow(Player player, ItemStack stack) {
    player.drop(stack, false, Prediction.SERVER_ONLY);
  }
}
