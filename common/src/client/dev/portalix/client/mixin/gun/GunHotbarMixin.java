package dev.portalix.client.mixin.gun;

import dev.portalix.item.PortalGunIdentity;
import java.util.List;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Hotbar.class)
abstract class GunHotbarMixin {
  @Inject(method = "load", at = @At("RETURN"))
  private void portalix$copyGuns(CallbackInfoReturnable<List<ItemStack>> result) {
    // Both the saved hotbars tab and the load shortcut decode new stacks. The original
    // gun can be anywhere, including in another player's inventory.
    result.getReturnValue().forEach(PortalGunIdentity::clearHotbarCopy);
  }
}
