package dev.portalix.compat.minecraft;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

public final class StoredItems {
  private StoredItems() {}

  public static List<ItemStack> copies(ItemContainerContents container) {
    return container.allItemsCopyStream().toList();
  }

  public static List<ItemStack> copies(BundleContents bundle) {
    return bundle.itemCopyStream().toList();
  }

  public static BundleContents bundle(List<ItemStack> items) {
    return new BundleContents(items.stream().map(ItemStackTemplate::fromNonEmptyStack).toList());
  }
}
