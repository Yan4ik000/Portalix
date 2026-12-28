package dev.portalix.paper;

import dev.portalix.platform.RegistryPlatform;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;

public final class PaperRegistryPlatform implements RegistryPlatform {
  private static final Map<ResourceLocation, ResourceLocation> ITEM_ALIASES = new HashMap<>();

  @Override
  @SuppressWarnings("unchecked")
  public <T, R extends T> Supplier<R> register(
      ResourceKey<? extends Registry<T>> registry, ResourceLocation id, Supplier<R> factory) {
    Registry<T> target = (Registry<T>) BuiltInRegistries.REGISTRY.get(registry.location());
    R value = Registry.register(target, id, factory.get());
    return () -> value;
  }

  @Override
  public void addItemAlias(ResourceLocation previous, ResourceLocation current) {
    ITEM_ALIASES.put(previous, current);
  }

  public static ResourceLocation resolveItem(ResourceLocation id) {
    return ITEM_ALIASES.getOrDefault(id, id);
  }

  @Override
  public void appendItems(ResourceKey<CreativeModeTab> tab, List<Supplier<Item>> items) {
    // The Fabric and NeoForge clients populate their own creative tabs.
  }
}
