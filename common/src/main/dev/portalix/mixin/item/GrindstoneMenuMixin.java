package dev.portalix.mixin.item;

import dev.portalix.item.GrindstoneSlot;
import dev.portalix.item.PotatOS;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
  @Shadow @Final private Container repairSlots;
  @Shadow @Final private Container resultSlots;
  @Shadow @Final private ContainerLevelAccess access;

  @ModifyArg(
      method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/inventory/GrindstoneMenu;addSlot(Lnet/minecraft/world/inventory/Slot;)Lnet/minecraft/world/inventory/Slot;"))
  private Slot portalix$grindstoneSlot(Slot slot) {
    if (slot.container != repairSlots && slot.container != resultSlots) return slot;
    return new GrindstoneSlot(slot, repairSlots, access);
  }

  @Inject(method = "computeResult", at = @At("HEAD"), cancellable = true)
  private void portalix$detachPotatos(ItemStack first, ItemStack second, CallbackInfoReturnable<ItemStack> cir) {
    if (!PotatOS.attached(first) && !PotatOS.attached(second)) return;
    var gun = first.isEmpty() ? second : first;
    cir.setReturnValue((first.isEmpty() || second.isEmpty()) && gun.getCount() == 1
        ? PotatOS.detach(gun) : ItemStack.EMPTY);
  }
}
