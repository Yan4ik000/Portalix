package dev.portalix.mixin.item;

import dev.portalix.item.GunRecipeBook;
import dev.portalix.item.GunUpgradeRecipe;
import dev.portalix.item.PortalGunItem;
import dev.portalix.item.PotatOS;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StackedItemContents.class)
abstract class GunRecipeContentsMixin implements GunRecipeBook {
  @Unique private boolean portalix$bareGun;

  @Inject(method = "accountStack(Lnet/minecraft/world/item/ItemStack;I)V", at = @At("HEAD"), cancellable = true)
  private void portalix$countGun(ItemStack stack, int limit, CallbackInfo ci) {
    if (limit <= 0 || !(stack.getItem() instanceof PortalGunItem)) return;
    if (!PotatOS.attached(stack)) portalix$bareGun = true;
    else if (GunRecipeBook.installingPotatos()) ci.cancel();
  }

  @Inject(method = "clear", at = @At("HEAD"))
  private void portalix$clear(CallbackInfo ci) {
    portalix$bareGun = false;
  }

  @Inject(method = "canCraft(Lnet/minecraft/world/item/crafting/Recipe;ILnet/minecraft/world/entity/player/StackedContents$Output;)Z",
      at = @At("HEAD"), cancellable = true)
  private void portalix$checkGun(Recipe<?> recipe, int amount, StackedContents.Output<Holder<Item>> output,
      CallbackInfoReturnable<Boolean> cir) {
    if (!portalix$bareGun && recipe instanceof GunUpgradeRecipe upgrade && upgrade.installsPotatos())
      cir.setReturnValue(false);
  }

  @Override
  public boolean portalix$hasBareGun() {
    return portalix$bareGun;
  }
}
