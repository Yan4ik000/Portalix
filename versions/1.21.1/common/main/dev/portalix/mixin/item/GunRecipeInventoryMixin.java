package dev.portalix.mixin.item;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.item.GunRecipeBook;
import dev.portalix.item.PortalGunItem;
import dev.portalix.item.PotatOS;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Inventory.class)
abstract class GunRecipeInventoryMixin {
  @WrapOperation(method = "findSlotMatchingUnusedItem", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/item/ItemStack;isSameItemSameComponents(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
  private boolean portalix$matchGun(ItemStack sample, ItemStack stack, Operation<Boolean> original) {
    // The sample is rebuilt from an item ID, without the gun's UUID or attachment.
    if (GunRecipeBook.PLACING.isBound() && sample.getItem() instanceof PortalGunItem)
      return stack.is(sample.getItem()) && (!GunRecipeBook.installingPotatos() || !PotatOS.attached(stack));
    return original.call(sample, stack);
  }
}
