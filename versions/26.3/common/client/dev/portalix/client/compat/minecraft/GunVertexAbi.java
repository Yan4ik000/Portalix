package dev.portalix.client.compat.minecraft;

import com.mojang.renderpearl.api.GpuFormat;
import dev.portalix.client.compat.minecraft.GunVertexFormat.Layout;
import java.nio.ByteBuffer;

public final class GunVertexAbi {
  public static final Layout FORMAT = GunVertexFormat.layout(GunVertexFormat.builder()
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Color", GpuFormat.RGBA8_UNORM)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("UV1", GpuFormat.RG16_SINT)
      .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
      .build());

  private GunVertexAbi() {}

  public static boolean mutableAttributes(Layout format) {
    boolean light = validate(format, "UV2", GpuFormat.RG16_SINT);
    boolean entity = validate(format, "iris_Entity", GpuFormat.RGBA16_UINT);
    return light || entity;
  }

  private static boolean validate(Layout format, String name, GpuFormat expected) {
    var element = format.vertex().getElement(name);
    if (element == null) return false;
    if (element.format() != expected || element.offset() < 0
        || element.offset() % Short.BYTES != 0
        || element.offset() > format.getVertexSize() - expected.blockSize()) {
      throw new IllegalArgumentException("Unsupported gun vertex attribute " + element
          + "; expected " + expected + " within vertex stride " + format.getVertexSize());
    }
    return true;
  }

  public static boolean update(ByteBuffer encoded, Layout format,
      int light, int nextLight, long context, long nextContext) {
    var lightElement = light != nextLight ? format.vertex().getElement("UV2") : null;
    var entityElement = context != nextContext ? format.vertex().getElement("iris_Entity") : null;
    if (lightElement == null && entityElement == null) return false;
    for (int vertex = 0; vertex < encoded.remaining(); vertex += format.getVertexSize()) {
      if (lightElement != null) {
        int offset = vertex + lightElement.offset();
        encoded.putShort(offset, (short) nextLight);
        encoded.putShort(offset + 2, (short) (nextLight >>> 16));
      }
      if (entityElement != null) {
        int offset = vertex + entityElement.offset();
        encoded.putShort(offset, (short) (nextContext >>> 32));
        encoded.putShort(offset + 2, (short) (nextContext >>> 16));
        encoded.putShort(offset + 4, (short) nextContext);
      }
    }
    return true;
  }
}
