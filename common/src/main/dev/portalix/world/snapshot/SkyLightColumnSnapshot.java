package dev.portalix.world.snapshot;

import static dev.portalix.world.snapshot.LightSectionSnapshot.branchHash;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

public final class SkyLightColumnSnapshot {
  private static final int BITS = 5;
  private static final int WIDTH = 1 << BITS;
  private static final VarHandle CACHED_LEAF = MethodHandles.arrayElementVarHandle(Leaf[].class);
  private final Leaf[] recent = new Leaf[WIDTH];
  private Node root;
  private Object owner = new Object();
  private int defaultValue;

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
    final long mask;
    final long prefix;
    final Long2IntOpenHashMap columns;

    Leaf(Object owner, long hash, int shift) {
      super(owner);
      mask = (1L << shift) - 1;
      prefix = hash & mask;
      columns = new Long2IntOpenHashMap();
    }

    Leaf(Object owner, Leaf source) {
      super(owner);
      mask = source.mask;
      prefix = source.prefix;
      columns = source.columns.clone();
    }
  }

  public SkyLightColumnSnapshot(Long2IntOpenHashMap columns) {
    defaultValue = columns.defaultReturnValue();
    var entries = columns.long2IntEntrySet().fastIterator();
    while (entries.hasNext()) {
      var entry = entries.next();
      put(entry.getLongKey(), entry.getIntValue());
    }
  }

  private SkyLightColumnSnapshot(Node root, int defaultValue) {
    this.root = root;
    this.defaultValue = defaultValue;
  }

  public SkyLightColumnSnapshot copy() {
    owner = new Object();
    return new SkyLightColumnSnapshot(root, defaultValue);
  }

  private Leaf leaf(long hash) {
    if (!(root instanceof Branch first)) return (Leaf) root;
    int slot = (int) hash & (WIDTH - 1);
    var cached = (Leaf) CACHED_LEAF.getOpaque(recent, slot);
    if (cached != null && (hash & cached.mask) == cached.prefix) return cached;
    Node node = first.children[slot];
    int shift = BITS;
    while (node instanceof Branch branch) {
      node = branch.children[(int) (hash >>> shift) & (WIDTH - 1)];
      shift += BITS;
    }
    var leaf = (Leaf) node;
    if (leaf != null) CACHED_LEAF.setOpaque(recent, slot, leaf);
    return leaf;
  }

  public int get(long column) {
    var leaf = leaf(branchHash(column));
    return leaf == null ? defaultValue : leaf.columns.getOrDefault(column, defaultValue);
  }

  public int put(long column, int top) {
    long hash = branchHash(column);
    var leaf = leaf(hash);
    int previous = leaf == null ? defaultValue : leaf.columns.getOrDefault(column, defaultValue);
    if (leaf == null || !leaf.columns.containsKey(column) || previous != top)
      change(column, hash, top, false);
    return previous;
  }

  public int remove(long column) {
    long hash = branchHash(column);
    var leaf = leaf(hash);
    if (leaf == null || !leaf.columns.containsKey(column)) return defaultValue;
    int previous = leaf.columns.get(column);
    change(column, hash, 0, true);
    return previous;
  }

  public void defaultReturnValue(int value) {
    defaultValue = value;
  }

  private void change(long column, long hash, int top, boolean remove) {
    root = update(root, column, hash, 0, top, remove);
    // Every cached path in this subtree starts at the same slot, including when a leaf splits.
    CACHED_LEAF.setOpaque(recent, (int) hash & (WIDTH - 1), null);
  }

  private Node update(Node node, long column, long hash, int shift, int top, boolean remove) {
    if (node == null) node = new Leaf(owner, hash, shift);
    if (node instanceof Leaf leaf) {
      if (!remove && leaf.columns.size() == WIDTH && !leaf.columns.containsKey(column)) {
        node = new Branch(owner);
        var entries = leaf.columns.long2IntEntrySet().fastIterator();
        while (entries.hasNext()) {
          var entry = entries.next();
          node =
              update(
                  node,
                  entry.getLongKey(),
                  branchHash(entry.getLongKey()),
                  shift,
                  entry.getIntValue(),
                  false);
        }
      } else {
        if (leaf.owner != owner) leaf = new Leaf(owner, leaf);
        if (remove) leaf.columns.remove(column);
        else leaf.columns.put(column, top);
        return leaf.columns.isEmpty() ? null : leaf;
      }
    }
    var branch = (Branch) node;
    if (branch.owner != owner) branch = new Branch(owner, branch);
    int index = (int) (hash >>> shift) & (WIDTH - 1);
    Node previous = branch.children[index];
    Node next = update(previous, column, hash, shift + BITS, top, remove);
    branch.children[index] = next;
    if (previous == null && next != null) branch.count++;
    else if (previous != null && next == null) branch.count--;
    return branch.count == 0 ? null : branch;
  }
}
