package dev.portalix.client.portal.scene;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class PortalCameraRenderState {
  public Vec3 pos;
  public net.minecraft.core.BlockPos blockPos;
  public final Quaternionf orientation = new Quaternionf();
  public final Matrix4f projectionMatrix = new Matrix4f();
  public final Matrix4f viewRotationMatrix = new Matrix4f();
  public Frustum cullFrustum;
  public float xRot;
  public float yRot;
  public float depthFar;
  public float depthNear;
  public void capture(Camera camera, Matrix4f projection, Matrix4f modelView, float near, float far) {
    pos = camera.getPosition();
    blockPos = camera.getBlockPosition().immutable();
    orientation.set(camera.rotation());
    projectionMatrix.set(projection);
    viewRotationMatrix.set(modelView);
    cullFrustum = null;
    xRot = camera.getXRot();
    yRot = camera.getYRot();
    depthNear = near;
    depthFar = far;
  }
}
