package dev.portalix.client.portal.clip;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class PortalClipping {
  public static final String UNIFORM_NAME = "PortalClip";
  public static final RenderPipeline.UniformDescription UNIFORM =
      new RenderPipeline.UniformDescription(UNIFORM_NAME, UniformType.UNIFORM_BUFFER);
  private static DynamicUniformStorage<PortalClipPlanes> storage;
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
    if (storage == null) storage = new DynamicUniformStorage<>("Portal clip planes", 128, 16);
    return storage.writeUniform(planes);
  }

  public static void withEntity(PortalEntityClipMask mask, Runnable render) {
    if (mask == null) {
      render.run();
      return;
    }
    var client = Minecraft.getInstance();
    var camera = PortalSceneFrame.cameraState();
    if (camera == null)
      camera = client.gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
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
    var previous = current;
    current = null;
    try {
      render.run();
    } finally {
      current = previous;
    }
  }

  public static GpuBufferSlice uniform() {
    if (current != null) return current;
    var camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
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
