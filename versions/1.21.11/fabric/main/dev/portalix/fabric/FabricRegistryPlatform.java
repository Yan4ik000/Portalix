package dev.portalix.fabric;

import dev.portalix.platform.RegistryPlatform;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;

public final class FabricRegistryPlatform implements RegistryPlatform {
  @Override
  @SuppressWarnings("unchecked")
  public <T, R extends T> Supplier<R> register(
      ResourceKey<? extends Registry<T>> registry, Identifier id, Supplier<R> factory) {
    Registry<T> target = (Registry<T>) BuiltInRegistries.REGISTRY.getValue(registry.identifier());
    R value = Registry.register(target, id, factory.get());
    if (value instanceof RecipeSerializer<?> serializer) {
      RecipeSynchronization.synchronizeRecipeSerializer(serializer);
    }
    return () -> value;
  }

  @Override
  public void addItemAlias(Identifier previous, Identifier current) {
    BuiltInRegistries.ITEM.addAlias(previous, current);
  }

  @Override
  public void appendItems(ResourceKey<CreativeModeTab> tab, List<Supplier<Item>> items) {
    FabricCreativeTabs.appendItems(tab, items);
  }
}
