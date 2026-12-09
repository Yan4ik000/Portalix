package dev.portalix.client.portal.clip;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class PortalClipping {
  public static final String UNIFORM_NAME = "PortalClip";
  public static final BindGroupLayout LAYOUT =
      BindGroupLayout.builder().withUniform(UNIFORM_NAME, UniformType.UNIFORM_BUFFER).build();
  private static DynamicGpuDataStorageMapped<PortalClipPlanes> storage;
  private static GpuBufferSlice disabled;
  private static Vec3 disabledCamera;
  private static GpuBufferSlice current;
  private static PortalEndpoint scenePortal;

  private PortalClipping() {}

  public static void begin(
      Matrix4fc projection, Matrix4fc rotation, Vec3 camera, PortalEndpoint exit) {
    scenePortal = exit;
    current = write(PortalClipPlanes.scene(projection, rotation, camera, exit));
  }

  public static void end() {
    scenePortal = null;
    current = null;
  }

  private static GpuBufferSlice write(PortalClipPlanes planes) {
    if (storage == null)
      storage = new DynamicGpuDataStorageMapped<>("Portal clip planes", 128, GpuBuffer.USAGE_UNIFORM, 16);
    return storage.writeData(planes);
  }

  public static void withEntity(PortalEntityClipMask mask, Runnable render) {
    if (mask == null) {
      render.run();
      return;
    }
    var client = Minecraft.getInstance();
    var camera = PortalSceneFrame.cameraState();
    if (camera == null)
      camera = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
    var previous = current;
    var projection = PortalSceneManager.surfaceProjection();
    var rotation = new Matrix4f(camera.viewRotationMatrix);
    current = write(PortalClipPlanes.entity(projection, rotation, camera.pos, scenePortal, mask));
    try {
      render.run();
    } finally {
      current = previous;
    }
  }

  public static boolean active() {
    return current != null;
  }

  public static void without(Runnable render) {
    withUniform(null, render);
  }

  public static <T> T without(Supplier<T> operation) {
    var previous = current;
    current = null;
    try {
      return operation.get();
    } finally {
      current = previous;
    }
  }

  public static void withUniform(GpuBufferSlice uniform, Runnable render) {
    var previous = current;
    current = uniform;
    try {
      render.run();
    } finally {
      current = previous;
    }
  }

  public static GpuBufferSlice uniform() {
    if (current != null) return current;
    var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
    if (disabled == null || !camera.equals(disabledCamera)) {
      disabled = write(PortalClipPlanes.disabled(camera));
      disabledCamera = camera;
    }
    return disabled;
  }

  public static void endFrame() {
    disabled = null;
    disabledCamera = null;
    if (storage != null) storage.endFrame();
  }

  public static void close() {
    current = null;
    if (storage != null) storage.close();
    storage = null;
    disabled = null;
    disabledCamera = null;
  }
}
