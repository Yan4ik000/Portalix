package dev.portalix.item;

import dev.portalix.PortalixMod;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

final class GunUpgrade {
  private GunUpgrade() {}

  static ItemStack baseGun(CraftingInput input) {
    ItemStack base = ItemStack.EMPTY;
    for (var stack : input.items()) {
      if (PortalixMod.isPortalix(stack)) {
        if (!base.isEmpty() || stack.getCount() != 1) return ItemStack.EMPTY;
        base = stack;
      }
    }
    return base;
  }

  static ItemStack assemble(CraftingInput input, Function<ItemStack, ItemStack> transmute) {
    var base = baseGun(input);
    if (base.isEmpty()) return ItemStack.EMPTY;
    var result = transmute.apply(base);
    if (!result.isEmpty()) {
      var identity = PortalGunIdentity.get(base);
      if (identity != null) result.set(PortalGunIdentity.ID.get(), identity);
      else result.remove(PortalGunIdentity.ID.get());
    }
    return result;
  }
}
