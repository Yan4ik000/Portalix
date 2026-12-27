package dev.portalix.mixin.item;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.compat.java.ScopedValue;
import dev.portalix.item.GunRecipeBook;
import dev.portalix.item.GunUpgradeRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu.PostPlaceAction;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractCraftingMenu.class)
abstract class GunRecipePlacementMixin {
  @WrapMethod(method = "handlePlacement")
  private PostPlaceAction portalix$place(boolean all, boolean drop, RecipeHolder<?> recipe, ServerLevel level,
      Inventory inventory, Operation<PostPlaceAction> original) {
    if (recipe.value() instanceof GunUpgradeRecipe upgrade && upgrade.installsPotatos()) {
      return ScopedValue.where(GunRecipeBook.PLACING, upgrade).call(() ->
          original.call(all, drop, recipe, level, inventory));
    }
    return original.call(all, drop, recipe, level, inventory);
  }
}
