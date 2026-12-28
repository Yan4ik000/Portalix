package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class PortalDistanceSort {
  private long[] keys = new long[0];

  public static void warmup() {
    // The first portal can see thousands of water quads before any view has sorted a section.
    var centers = new Vector3f[16 * 16 * 16];
    for (int i = 0; i < centers.length; i++)
      centers[i] = new Vector3f(i & 15, i >> 8, i >> 4 & 15);
    var state = new MeshData.SortState(centers, VertexFormat.IndexType.SHORT);
    var sort = new PortalDistanceSort();
    var indices = ByteBuffer.allocateDirect(centers.length * 6 * Short.BYTES).order(ByteOrder.nativeOrder());
    var order = new int[centers.length];
    var eye = new Vector3f();
    for (int section = 0; section < 16; section++) {
      eye.set(8, 8, -16 * section);
      if (sort.update(state, eye, order, section != 0)) sort.writeIndices(indices, state);
    }
  }

  boolean update(MeshData.SortState state, Vector3fc camera, int @Nullable [] order, boolean initialized) {
    var centers = state.centroids();
    if (keys.length < centers.length) keys = new long[Math.max(centers.length, keys.length * 2)];
    boolean ordered = true;
    long previous = Long.MIN_VALUE;
    for (int i = 0; i < centers.length; i++) {
      int quad = initialized && order != null ? order[i] : i;
      // Squared distances are nonnegative. Descending IEEE bits followed by the source
      // index give the same stable tie breaking as Minecraft's distance merge sort.
      int distance = Float.floatToIntBits(camera.distanceSquared(centers[quad]));
      long key = ((long) ~distance << 32) | quad;
      if (key < previous) ordered = false;
      keys[i] = key;
      previous = key;
    }
    if (ordered && initialized && order != null) return false;
    if (!ordered) Arrays.sort(keys, 0, centers.length);
    if (order != null)
      for (int i = 0; i < centers.length; i++) order[i] = (int) keys[i];
    return true;
  }

  ByteBuffer writeIndices(ByteBuffer target, MeshData.SortState state) {
    // The low bits already contain the permutation. A one-off primary sort needs
    // no per-section copy of it, even when the previous view saw no terrain.
    var type = state.indexType();
    target.clear();
    for (int i = 0; i < state.centroids().length; i++) {
      int vertex = (int) keys[i] * 4;
      if (type == VertexFormat.IndexType.SHORT) {
        target.putShort((short) vertex).putShort((short) (vertex + 1)).putShort((short) (vertex + 2))
            .putShort((short) (vertex + 2)).putShort((short) (vertex + 3)).putShort((short) vertex);
      } else {
        target.putInt(vertex).putInt(vertex + 1).putInt(vertex + 2)
            .putInt(vertex + 2).putInt(vertex + 3).putInt(vertex);
      }
    }
    return target.flip();
  }
}
