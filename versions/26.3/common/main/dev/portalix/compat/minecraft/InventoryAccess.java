package dev.portalix.compat.minecraft;

import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;

public final class InventoryAccess {
  private InventoryAccess() {}

  public static int selectedSlot(Player player) {
    return player.getInventory().getSelectedSlot();
  }

  public static boolean isPickup(Entity entity) {
    return entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof AbstractArrow;
  }

  public static void returnItem(Player player, ItemStack stack) {
    player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
  }

  public static void dropOverflow(Player player, ItemStack stack) {
    player.drop(stack, false, Prediction.SERVER_ONLY);
  }
}
