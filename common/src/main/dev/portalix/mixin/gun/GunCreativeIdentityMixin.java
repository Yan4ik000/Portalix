package dev.portalix.mixin.gun;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.portalix.item.PortalGunIdentity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(AbstractContainerMenu.class)
abstract class GunCreativeIdentityMixin {
  // Creative swaps arrive as separate slot packets. Only the menu knows whether a
  // second occurrence of the same gun is a clone or an unfinished move.
  @ModifyArg(method = "doClick", slice = @Slice(from = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/player/Player;hasInfiniteMaterials()Z")),
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/inventory/AbstractContainerMenu;setCarried(Lnet/minecraft/world/item/ItemStack;)V"),
      require = 1, allow = 1)
  private ItemStack portalix$cloneGun(ItemStack stack) {
    PortalGunIdentity.clearCopy(stack);
    return stack;
  }

  // A drag distributes the original stack. Only creative drag can fill more than
  // one slot with an unstackable item.
  @ModifyExpressionValue(method = "doClick", at = @At(value = "INVOKE", ordinal = 0, target =
      "Lnet/minecraft/world/item/ItemStack;copyWithCount(I)Lnet/minecraft/world/item/ItemStack;"))
  private ItemStack portalix$dragGun(ItemStack stack, @Share("placedGun") LocalBooleanRef placed) {
    if (placed.get()) PortalGunIdentity.clearCopy(stack);
    else placed.set(true);
    return stack;
  }
}
