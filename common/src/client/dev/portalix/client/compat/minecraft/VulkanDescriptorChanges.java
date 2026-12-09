package dev.portalix.client.compat.minecraft;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

public final class VulkanDescriptorChanges<T> {
  private final BitSet dirty;
  private final ArrayList<T> entries = new ArrayList<>();
  private final IntArrayList bindings = new IntArrayList();

  public VulkanDescriptorChanges(int count) {
    dirty = new BitSet(count);
  }

  public void mark(int binding) {
    dirty.set(binding);
  }

  public List<T> select(List<T> all) {
    if (dirty.isEmpty()) return List.of();
    entries.clear();
    bindings.clear();
    for (int binding = dirty.nextSetBit(0); binding >= 0; binding = dirty.nextSetBit(binding + 1)) {
      entries.add(all.get(binding));
      bindings.add(binding);
    }
    return entries;
  }

  public int binding(int selected) {
    return bindings.getInt(selected);
  }

  public void clear() {
    dirty.clear();
  }
}
