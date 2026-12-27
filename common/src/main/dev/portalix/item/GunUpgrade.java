package dev.portalix.item;

import dev.portalix.PortalixMod;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;

record GunUpgrade(Item target, boolean installsPotatos) {
  GunUpgrade(Item target, DataComponentPatch components) {
    // Recipe loading can precede binding the item's default components.
    this(target, PotatOS.addedBy(components));
  }

  // The recipe book and its autofill only see ingredients, never matches().
  // Expand the tag after reload, when item tags and default components are bound.
  List<Ingredient> ingredients(List<Ingredient> inputs) {
    if (installsPotatos) return inputs;
    return inputs.stream().map(input -> {
      if (!input.test(target.getDefaultInstance())) return input;
      var guns = Arrays.stream(PortalGunVariant.values()).map(ModItems::gun)
          .filter(gun -> gun != target && input.test(gun.getDefaultInstance()))
          .toArray(Item[]::new);
      return Ingredient.of(guns);
    }).toList();
  }

  boolean matches(CraftingInput input) {
    var base = baseGun(input);
    if (base.isEmpty()) return false;
    return installsPotatos ? !PotatOS.attached(base) : !base.is(target);
  }

  private static ItemStack baseGun(CraftingInput input) {
    ItemStack base = ItemStack.EMPTY;
    for (var stack : input.items()) {
      if (PortalixMod.isPortalix(stack)) {
        if (!base.isEmpty() || stack.getCount() != 1) return ItemStack.EMPTY;
        base = stack;
      }
    }
    return base;
  }

  ItemStack assemble(CraftingInput input, Function<ItemStack, ItemStack> transmute) {
    var base = baseGun(input);
    if (base.isEmpty()) return ItemStack.EMPTY;
    if (installsPotatos) {
      var result = base.copy();
      PotatOS.attach(result);
      return result;
    }
    var result = transmute.apply(base);
    if (!result.isEmpty()) {
      if (PotatOS.attached(base)) PotatOS.attach(result);
      var identity = PortalGunIdentity.get(base);
      if (identity != null) result.set(PortalGunIdentity.ID.get(), identity);
      else result.remove(PortalGunIdentity.ID.get());
    }
    return result;
  }
}
