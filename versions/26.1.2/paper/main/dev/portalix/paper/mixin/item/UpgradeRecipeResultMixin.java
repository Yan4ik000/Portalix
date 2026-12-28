package dev.portalix.paper.mixin.item;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.item.GunUpgradeRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.inventory.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CustomRecipe.class)
abstract class UpgradeRecipeResultMixin {
  @ModifyExpressionValue(method = "toBukkitRecipe", at = @At(value = "INVOKE",
      target = "Lorg/bukkit/inventory/ItemStack;empty()Lorg/bukkit/inventory/ItemStack;"))
  private ItemStack portalix$upgradeResult(ItemStack original) {
    return (Object) this instanceof GunUpgradeRecipe recipe
        ? CraftItemStack.asBukkitCopy(recipe.resultStack()) : original;
  }
}
