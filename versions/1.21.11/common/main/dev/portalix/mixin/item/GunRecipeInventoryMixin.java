package dev.portalix.mixin.item;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.item.GunRecipeBook;
import dev.portalix.item.PotatOS;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Inventory.class)
abstract class GunRecipeInventoryMixin {
  @ModifyReturnValue(method = "isUsableForCrafting", at = @At("RETURN"))
  private static boolean portalix$usable(boolean usable, ItemStack stack) {
    return usable && (!GunRecipeBook.installingPotatos() || !PotatOS.attached(stack));
  }
}
