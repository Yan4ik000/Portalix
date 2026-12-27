package dev.portalix.item;

import dev.portalix.compat.java.ScopedValue;

public interface GunRecipeBook {
  // Vanilla counts items and later searches the inventory by item type. Both passes
  // must exclude attached guns for installation, but allow them for recoloring.
  ScopedValue<GunUpgradeRecipe> PLACING = ScopedValue.newInstance();

  static boolean installingPotatos() {
    return PLACING.isBound() && PLACING.get().installsPotatos();
  }

  boolean portalix$hasBareGun();
}
