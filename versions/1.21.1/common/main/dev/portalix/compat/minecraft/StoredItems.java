package dev.portalix.compat.minecraft;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

public final class StoredItems {
  private StoredItems() {}

  public static List<ItemStack> copies(ItemContainerContents container) {
    return container.stream().toList();
  }

  public static List<ItemStack> copies(BundleContents bundle) {
    var items = new ArrayList<ItemStack>();
    for (var item : bundle.items()) items.add(item.copy());
    return items;
  }

  public static BundleContents bundle(List<ItemStack> items) {
    return new BundleContents(items);
  }
}
