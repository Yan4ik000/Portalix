package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.vertex.MeshData;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

/** A VAO owns its element binding. Restore the section's binding after drawing a portal view. */
public final class PortalTranslucentIndices implements AutoCloseable {
  public interface Access {
    PortalTranslucentIndices portalix$indices();
  }

  private IdentityHashMap<MeshData.SortState, Order> orders = new IdentityHashMap<>();
  private final PortalDistanceSort sort = new PortalDistanceSort();
  private final Vector3f relative = new Vector3f();
  private ByteBuffer staging;
  private int generation;

  private static final class Order {
    private final int buffer;
    private final long column;
    private final int[] quads;
    private int generation;
    private Vec3 eye;

    private Order(MeshData.SortState state, BlockPos origin, int buffer) {
      this.buffer = buffer;
      column = ChunkPos.asLong(origin);
      quads = new int[state.centroids().length];
    }
  }

  public void exchange(@Nullable PortalTranslucentIndices incoming) {
    PortalSortSpace.cross();
    if (incoming == null) return;
    // Transfer the map before the destination starts rendering the reverse view.
    // Rebuilds publish a new SortState, so changed geometry can never inherit old indices.
    var previous = orders;
    orders = incoming.orders;
    incoming.orders = previous;
  }

  public void install(PortalTerrainBufferAccess storage, MeshData.@Nullable SortState state, Vec3 eye, BlockPos origin) {
    if (state == null || !storage.portalix$matches(state)) return;
    if (state.centroids().length > 1) {
      var order = orders.remove(state);
      if (order != null) {
        // The section VAO is already bound. Give vanilla ownership of the portal EBO,
        // including future native uploads and deletion when the section is unloaded.
        int previous = storage.portalix$indexBuffer();
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, order.buffer);
        storage.portalix$indexBuffer(order.buffer);
        GL15.glDeleteBuffers(previous);
      }
      update(order, state, eye, origin);
    }
    storage.portalix$sortSpace(PortalSortSpace.current());
  }

  public void draw(PortalTerrainBufferAccess storage, MeshData.SortState state, Vec3 eye,
      BlockPos origin, Runnable draw) {
    if (!storage.portalix$matches(state)) {
      draw.run();
      return;
    }
    int previous = storage.portalix$indexBuffer();
    var order = orders.get(state);
    if (order == null) {
      order = new Order(state, origin, GL15.glGenBuffers());
      orders.put(state, order);
    }
    order.generation = generation;
    GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, order.buffer);
    try {
      update(order, state, eye, origin);
      draw.run();
    } finally {
      GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, previous);
    }
  }

  private void update(@Nullable Order order, MeshData.SortState state, Vec3 eye, BlockPos origin) {
    if (order != null && eye.equals(order.eye)) return;
    relative.set((float) (eye.x - origin.getX()),
        (float) (eye.y - origin.getY()), (float) (eye.z - origin.getZ()));
    if (sort.update(state, relative, order == null ? null : order.quads, order != null && order.eye != null)) {
      int bytes = Math.multiplyExact(state.centroids().length, 6 * state.indexType().bytes);
      // glBufferData copies the client bytes. One staging buffer serves every section in this view.
      if (staging == null) staging = MemoryUtil.memAlloc(bytes);
      else if (staging.capacity() < bytes)
        staging = MemoryUtil.memRealloc(staging, Math.max(bytes, staging.capacity() * 2));
      GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER,
          sort.writeIndices(staging, state), GL15.GL_DYNAMIC_DRAW);
    }
    if (order != null) order.eye = eye;
  }

  public void unload(LongSet removed) {
    // Hidden views skip finish() and may keep their renderer until the next crossing.
    orders.values().removeIf(order -> {
      if (!removed.contains(order.column)) return false;
      GL15.glDeleteBuffers(order.buffer);
      return true;
    });
  }

  public void finish(boolean portal) {
    if (orders.isEmpty()) return;
    orders.values().removeIf(order -> {
      if (portal && order.generation == generation) return false;
      GL15.glDeleteBuffers(order.buffer);
      return true;
    });
    generation++;
  }

  @Override
  public void close() {
    orders.values().forEach(order -> GL15.glDeleteBuffers(order.buffer));
    orders.clear();
    if (staging != null) {
      MemoryUtil.memFree(staging);
      staging = null;
    }
  }
}
