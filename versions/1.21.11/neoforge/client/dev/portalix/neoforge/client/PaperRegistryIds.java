package dev.portalix.neoforge.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectSortedMap;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.RegistrySnapshot;

final class PaperRegistryIds extends RegistrySnapshot {
  private final Int2ObjectSortedMap<Identifier> ids;

  PaperRegistryIds(Registry<?> registry, List<ResourceKey<?>> entries) {
    super(registry, false);
    ids = PaperConfiguration.ids(entries, PaperRegistryIds::id, super.getIds().values());
  }

  static Identifier id(ResourceKey<?> key) {
    return key.identifier();
  }

  @Override
  public Int2ObjectSortedMap<Identifier> getIds() {
    return ids;
  }
}
