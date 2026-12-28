package dev.portalix.paper.mixin.item;

import dev.portalix.item.GunUpgradeRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CustomRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(CustomRecipe.class)
abstract class UpgradeRecipeResultMixin {
  @ModifyArg(method = "toBukkitRecipe", at = @At(value = "INVOKE", target =
      "Lorg/bukkit/craftbukkit/inventory/CraftItemStack;asCraftMirror(Lnet/minecraft/world/item/ItemStack;)Lorg/bukkit/craftbukkit/inventory/CraftItemStack;"))
  private ItemStack portalix$upgradeResult(ItemStack original) {
    return (Object) this instanceof GunUpgradeRecipe recipe ? recipe.resultStack() : original;
  }
}
