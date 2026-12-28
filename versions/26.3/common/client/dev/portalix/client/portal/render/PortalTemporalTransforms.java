package dev.portalix.client.portal.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

record PortalTemporalTransforms(Matrix4f view, Matrix4f texture, Vector4f color, Vector3f offset, Matrix4f previous)
    implements DynamicGpuDataStorage.DynamicGpuData {
  private static DynamicGpuDataStorageMapped<PortalTemporalTransforms> storage;

  static GpuBufferSlice upload(Matrix4fc view, Vector4f color, Vector3f offset, Matrix4f texture, Matrix4fc previous) {
    if (storage == null)
      storage = new DynamicGpuDataStorageMapped<>("Portal temporal transforms", 224, GpuBuffer.USAGE_UNIFORM, 4);
    return storage.writeData(new PortalTemporalTransforms(
        new Matrix4f(view), texture, color, offset, new Matrix4f(previous)));
  }

  @Override
  public void write(ByteBuffer buffer) {
    // std140 offsets in portal_transforms.glsl. ModelOffset occupies a full vec4 slot.
    int start = buffer.position();
    view.get(start, buffer);
    texture.get(start + 64, buffer);
    color.get(start + 128, buffer);
    offset.get(start + 144, buffer);
    previous.get(start + 160, buffer);
    buffer.position(start + 224);
  }

  static void endFrame() {
    if (storage != null) storage.endFrame();
  }

  static void close() {
    if (storage != null) storage.close();
    storage = null;
  }
}
