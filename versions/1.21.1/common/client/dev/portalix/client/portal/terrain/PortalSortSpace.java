package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Identifies which side of a camera crossing produced a translucent index order. */
public final class PortalSortSpace {
  private static volatile PortalSortSpace current = new PortalSortSpace();
  private static final ThreadLocal<PortalSortSpace> worker = new ThreadLocal<>();

  private PortalSortSpace() {}

  static void cross() {
    current = new PortalSortSpace();
  }

  static PortalSortSpace current() {
    return current;
  }

  static PortalSortSpace source() {
    var captured = worker.get();
    return captured == null ? current : captured;
  }

  public static Supplier<?> capture(Supplier<?> build) {
    // Capture on the worker, before it samples the sort eye. The queue can outlive
    // a camera crossing in either direction. Synchronous builds use the current eye.
    return () -> {
      var previous = worker.get();
      worker.set(current);
      try {
        return build.get();
      } finally {
        worker.set(previous);
      }
    };
  }

  public static Runnable publish(Runnable upload, VertexBuffer target, ByteBufferBuilder.@Nullable Result indices) {
    var terrain = (PortalTerrainBufferAccess) target;
    if (terrain.portalix$sortSpace() == null) return upload;
    var source = source();
    return () -> {
      if (!source.accepts(indices)) return;
      upload.run();
      terrain.portalix$sortSpace(source);
    };
  }

  boolean accepts(ByteBufferBuilder.@Nullable Result indices) {
    // Old geometry is still useful. Its indices will be fixed on the first primary
    // draw. An old index-only upload must never overwrite an already corrected VAO.
    if (indices == null || this == current) return true;
    indices.close();
    return false;
  }
}
