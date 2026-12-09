package dev.portalix.world.snapshot;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.world.level.chunk.DataLayer;

public final class LightSectionSnapshot {
  private static final int BITS = 5;
  private static final int WIDTH = 1 << BITS;
  private static final int CACHE_SIZE = 64;
  private static final VarHandle CACHED_COLUMN = MethodHandles.arrayElementVarHandle(Column[].class);
  // A published snapshot can be read by several mesh workers. Each slot is a single reference
  // to a keyed column, so racing readers can only evict each other's hints.
  private final Column[] recent = new Column[CACHE_SIZE];
  private Node root;
  private Object owner = new Object();

  private abstract static class Node {
    final Object owner;

    Node(Object owner) {
      this.owner = owner;
    }
  }

  private static final class Branch extends Node {
    final Node[] children;
    int count;

    Branch(Object owner) {
      super(owner);
      children = new Node[WIDTH];
    }

    Branch(Object owner, Branch source) {
      super(owner);
      children = source.children.clone();
      count = source.count;
    }
  }

  private static final class Leaf extends Node {
    final Long2ObjectOpenHashMap<Column> columns;

    Leaf(Object owner) {
      super(owner);
      columns = new Long2ObjectOpenHashMap<>();
    }

    Leaf(Object owner, Leaf source) {
      super(owner);
      columns = source.columns.clone();
    }
  }

  private static final class Column {
    final Object owner;
    final long position;
    final DataLayer[] layers;
    int count;

    Column(Object owner, long position) {
      this.owner = owner;
      this.position = position;
      layers = new DataLayer[WIDTH];
    }

    Column(Object owner, Column source) {
      this.owner = owner;
      position = source.position;
      layers = source.layers.clone();
      count = source.count;
    }
  }

  public LightSectionSnapshot(Long2ObjectOpenHashMap<DataLayer> layers) {
    var entries = layers.long2ObjectEntrySet().fastIterator();
    while (entries.hasNext()) {
      var entry = entries.next();
      put(entry.getLongKey(), entry.getValue());
    }
  }

  private LightSectionSnapshot(Node root) {
    this.root = root;
  }

  public LightSectionSnapshot copy() {
    owner = new Object();
    return new LightSectionSnapshot(root);
  }

  public DataLayer get(long section) {
    long position = section & -WIDTH;
    var column = column(position, HashCommon.mix(position));
    return column == null ? null : column.layers[(int) section & (WIDTH - 1)];
  }

  private Column column(long position, long hash) {
    int slot = (int) hash & (CACHE_SIZE - 1);
    var cached = (Column) CACHED_COLUMN.getOpaque(recent, slot);
    if (cached != null && cached.position == position) return cached;
    Node node = root;
    int shift = 0;
    while (node instanceof Branch branch) {
      node = branch.children[(int) (hash >>> shift) & (WIDTH - 1)];
      shift += BITS;
    }
    if (node == null) return null;
    var column = ((Leaf) node).columns.get(position);
    if (column != null) CACHED_COLUMN.setOpaque(recent, slot, column);
    return column;
  }

  public boolean contains(long section) {
    return get(section) != null;
  }

  public DataLayer put(long section, DataLayer layer) {
    long position = section & -WIDTH;
    long hash = HashCommon.mix(position);
    int index = (int) section & (WIDTH - 1);
    var previousColumn = column(position, hash);
    var previous = previousColumn == null ? null : previousColumn.layers[index];
    if (previous == layer) return previous;
    var column = previousColumn;
    if (column == null) column = new Column(owner, position);
    else if (column.owner != owner) column = new Column(owner, column);
    column.layers[index] = layer;
    if (previous == null) column.count++;
    else if (layer == null) column.count--;
    if (column.count == 0) column = null;
    if (column != previousColumn) {
      root = update(root, position, hash, 0, column);
      CACHED_COLUMN.setOpaque(recent, (int) hash & (CACHE_SIZE - 1), column);
    }
    return previous;
  }

  public DataLayer remove(long section) {
    return put(section, null);
  }

  private Node update(Node node, long position, long hash, int shift, Column column) {
    if (node == null) node = new Leaf(owner);
    if (node instanceof Leaf leaf) {
      if (column != null && leaf.columns.size() == WIDTH && !leaf.columns.containsKey(position)) {
        node = new Branch(owner);
        var entries = leaf.columns.long2ObjectEntrySet().fastIterator();
        while (entries.hasNext()) {
          var entry = entries.next();
          node =
              update(
                  node,
                  entry.getLongKey(),
                  HashCommon.mix(entry.getLongKey()),
                  shift,
                  entry.getValue());
        }
      } else {
        if (leaf.owner != owner) leaf = new Leaf(owner, leaf);
        if (column == null) leaf.columns.remove(position);
        else leaf.columns.put(position, column);
        return leaf.columns.isEmpty() ? null : leaf;
      }
    }
    var branch = (Branch) node;
    if (branch.owner != owner) branch = new Branch(owner, branch);
    int index = (int) (hash >>> shift) & (WIDTH - 1);
    Node previous = branch.children[index];
    Node next = update(previous, position, hash, shift + BITS, column);
    branch.children[index] = next;
    if (previous == null && next != null) branch.count++;
    else if (previous != null && next == null) branch.count--;
    return branch.count == 0 ? null : branch;
  }
}
