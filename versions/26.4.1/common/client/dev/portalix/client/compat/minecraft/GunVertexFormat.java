package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.mixin.feature.GunBufferFormatAccessor;
import java.util.IdentityHashMap;
import java.util.Map;

public final class GunVertexFormat {
  private static final Map<VertexFormat, Layout> LAYOUTS = new IdentityHashMap<>();

  private GunVertexFormat() {}

  static VertexFormat.Builder builder() {
    return VertexFormat.builder(0);
  }

  public static Layout layout(VertexFormat vertex) {
    return LAYOUTS.computeIfAbsent(vertex, Layout::new);
  }

  // Iris can extend the requested vertex layout in the BufferBuilder constructor.
  public static Layout encoded(BufferBuilder builder, MeshData data) {
    return layout(((GunBufferFormatAccessor) (Object) builder).portalix$format());
  }

  public record Layout(VertexFormat vertex) {
    public int getVertexSize() {
      return vertex.getVertexSize();
    }
  }
}
