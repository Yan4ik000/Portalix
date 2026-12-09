package dev.portalix.fabric;

import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;

final class FabricCreativeTabs {
  private FabricCreativeTabs() {}

  static void appendItems(ResourceKey<CreativeModeTab> tab, List<Supplier<Item>> items) {
    ItemGroupEvents.modifyEntriesEvent(tab).register(entries -> {
      for (var item : items) entries.accept(item.get());
    });
  }
}
