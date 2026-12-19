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
  private static final VarHandle CACHED_BUCKET = MethodHandles.arrayElementVarHandle(SectionBucket[].class);
  // A published snapshot can be read by several mesh workers. Each slot is a single reference
  // to a keyed 32-section vertical bucket, so racing readers can only evict each other's hints.
  private final SectionBucket[] recent = new SectionBucket[CACHE_SIZE];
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

    Branch(Object owner, Branch other) {
      super(owner);
      children = other.children.clone();
      count = other.count;
    }
  }

  private static final class Leaf extends Node {
    final Long2ObjectOpenHashMap<SectionBucket> buckets;

    Leaf(Object owner) {
      super(owner);
      buckets = new Long2ObjectOpenHashMap<>();
    }

    Leaf(Object owner, Leaf other) {
      super(owner);
      buckets = other.buckets.clone();
    }
  }

  /** Vertical band of 32 light sections sharing the upper bits of a packed {@code SectionPos}. */
  private static final class SectionBucket {
    final Object owner;
    final long position;
    final DataLayer[] layers;
    int count;

    SectionBucket(Object owner, long position) {
      this.owner = owner;
      this.position = position;
      layers = new DataLayer[WIDTH];
    }

    SectionBucket(Object owner, SectionBucket other) {
      this.owner = owner;
      position = other.position;
      layers = other.layers.clone();
      count = other.count;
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

  static long branchHash(long key) {
    // Both light trees store up to 32 entries in each fastutil leaf. Its table
    // uses the low bits of mix(key). Branching on those same bits would put
    // every entry of a deep leaf into the same probe chain.
    return Long.rotateRight(HashCommon.mix(key), Byte.SIZE);
  }

  public DataLayer get(long section) {
    long position = section & -WIDTH;
    var bucket = bucket(position, branchHash(position));
    return bucket == null ? null : bucket.layers[(int) section & (WIDTH - 1)];
  }

  private SectionBucket bucket(long position, long hash) {
    int slot = (int) hash & (CACHE_SIZE - 1);
    var cached = (SectionBucket) CACHED_BUCKET.getOpaque(recent, slot);
    if (cached != null && cached.position == position) return cached;
    Node node = root;
    int shift = 0;
    while (node instanceof Branch branch) {
      node = branch.children[(int) (hash >>> shift) & (WIDTH - 1)];
      shift += BITS;
    }
    if (node == null) return null;
    var bucket = ((Leaf) node).buckets.get(position);
    if (bucket != null) CACHED_BUCKET.setOpaque(recent, slot, bucket);
    return bucket;
  }

  public boolean contains(long section) {
    return get(section) != null;
  }

  public DataLayer put(long section, DataLayer layer) {
    long position = section & -WIDTH;
    long hash = branchHash(position);
    int index = (int) section & (WIDTH - 1);
    var previousBucket = bucket(position, hash);
    var previous = previousBucket == null ? null : previousBucket.layers[index];
    if (previous == layer) return previous;
    var bucket = previousBucket;
    if (bucket == null) bucket = new SectionBucket(owner, position);
    else if (bucket.owner != owner) bucket = new SectionBucket(owner, bucket);
    bucket.layers[index] = layer;
    if (previous == null) bucket.count++;
    else if (layer == null) bucket.count--;
    if (bucket.count == 0) bucket = null;
    if (bucket != previousBucket) {
      root = update(root, position, hash, 0, bucket);
      CACHED_BUCKET.setOpaque(recent, (int) hash & (CACHE_SIZE - 1), bucket);
    }
    return previous;
  }

  public DataLayer remove(long section) {
    return put(section, null);
  }

  private Node update(Node node, long position, long hash, int shift, SectionBucket bucket) {
    if (node == null) node = new Leaf(owner);
    if (node instanceof Leaf leaf) {
      if (bucket != null && leaf.buckets.size() == WIDTH && !leaf.buckets.containsKey(position)) {
        node = new Branch(owner);
        var entries = leaf.buckets.long2ObjectEntrySet().fastIterator();
        while (entries.hasNext()) {
          var entry = entries.next();
          node =
              update(
                  node,
                  entry.getLongKey(),
                  branchHash(entry.getLongKey()),
                  shift,
                  entry.getValue());
        }
      } else {
        if (leaf.owner != owner) leaf = new Leaf(owner, leaf);
        if (bucket == null) leaf.buckets.remove(position);
        else leaf.buckets.put(position, bucket);
        return leaf.buckets.isEmpty() ? null : leaf;
      }
    }
    var branch = (Branch) node;
    if (branch.owner != owner) branch = new Branch(owner, branch);
    int index = (int) (hash >>> shift) & (WIDTH - 1);
    Node previous = branch.children[index];
    Node next = update(previous, position, hash, shift + BITS, bucket);
    branch.children[index] = next;
    if (previous == null && next != null) branch.count++;
    else if (previous != null && next == null) branch.count--;
    return branch.count == 0 ? null : branch;
  }
}
