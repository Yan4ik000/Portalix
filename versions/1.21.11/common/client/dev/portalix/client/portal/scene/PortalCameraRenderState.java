package dev.portalix.client.portal.scene;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

public final class PortalCameraRenderState extends CameraRenderState {
  public final Matrix4f projectionMatrix = new Matrix4f();
  public final Matrix4f viewRotationMatrix = new Matrix4f();
  public Frustum cullFrustum;
  public float xRot;
  public float yRot;
  public float depthFar;
  float depthNear;
  public FogData fogData;
  public final Vector4f fogColor = new Vector4f();

  public PortalCameraRenderState() {
    orientation = new Quaternionf();
  }

  public static void extract(Camera camera, CameraRenderState state, float partialTick) {
    state.initialized = camera.isInitialized();
    state.pos = camera.position();
    state.blockPos = camera.blockPosition().immutable();
    state.entityPos = camera.entity().getPosition(partialTick);
    if (state.orientation == null) state.orientation = new Quaternionf();
    state.orientation.set(camera.rotation());
  }

  public void capture(Camera camera, Matrix4f projection, Matrix4f modelView, float near, float far,
      FogData fog, Vector4f color) {
    extract(camera, this, camera.getPartialTickTime());
    projectionMatrix.set(projection);
    viewRotationMatrix.set(modelView);
    cullFrustum = null;
    xRot = camera.xRot();
    yRot = camera.yRot();
    depthNear = near;
    depthFar = far;
    fogData = fog;
    fogColor.set(color);
  }
}
