package dev.portalix.test;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.phys.AABB;

final class RegressionVanilla {
  private RegressionVanilla() {}

  static ItemStack craft(CraftingRecipe recipe, CraftingInput input, ServerLevel level) {
    return recipe.assemble(input);
  }

  static void resetLootRandomSequence(ServerLevel level, Identifier key, int seed) {
    level.getServer().getRandomSequences().reset(key, 0, seed, false, false);
  }

  static Holder<SoundEvent> chickenStepSound() {
    return SoundEvents.CHICKEN_STEP;
  }

  static boolean isWithinAttackRange(Player player, ItemStack weapon, AABB target) {
    return player.isWithinAttackRange(weapon, target, 0);
  }
}
