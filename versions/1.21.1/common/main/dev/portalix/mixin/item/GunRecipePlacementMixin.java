package dev.portalix.mixin.item;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.compat.java.ScopedValue;
import dev.portalix.item.GunRecipeBook;
import dev.portalix.item.GunUpgradeRecipe;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlaceRecipe.class)
abstract class GunRecipePlacementMixin {
  @WrapMethod(method = "recipeClicked")
  private void portalix$place(ServerPlayer player, RecipeHolder<?> recipe, boolean all, Operation<Void> original) {
    if (recipe != null && recipe.value() instanceof GunUpgradeRecipe upgrade) {
      ScopedValue.where(GunRecipeBook.PLACING, upgrade).run(() -> original.call(player, recipe, all));
    } else original.call(player, recipe, all);
  }
}
