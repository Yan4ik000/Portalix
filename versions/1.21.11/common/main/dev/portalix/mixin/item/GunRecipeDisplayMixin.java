package dev.portalix.mixin.item;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.item.GunRecipeBook;
import dev.portalix.item.GunUpgradeRecipe;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RecipeDisplayEntry.class)
abstract class GunRecipeDisplayMixin {
  @Shadow public abstract RecipeDisplay display();

  // The client receives the result and ingredients, not the server's recipe object.
  @ModifyReturnValue(method = "canCraft", at = @At("RETURN"))
  private boolean portalix$canInstall(boolean craftable, StackedItemContents items) {
    if (!craftable || ((GunRecipeBook) items).portalix$hasBareGun()) return craftable;
    return !(display().result() instanceof SlotDisplay.ItemStackSlotDisplay result)
        || !GunUpgradeRecipe.installsPotatos(result);
  }
}
