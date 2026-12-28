package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.mixin.camera.CameraAccessor;
import dev.portalix.client.portal.camera.CameraOrientationAccess;
import dev.portalix.client.portal.camera.PortalCameraEnvironment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;

abstract class PortalViewCamera extends Camera {
  final PortalViewProjection view = new PortalViewProjection();
  private ClientLevel environmentLevel;
  private Vec3 environmentPosition;
  private FogType fluid;

  public void markExtracted() {
    view.consumeTerrainPreparationChange(getPosition());
  }

  public Vec3 environmentPosition() {
    return environmentPosition;
  }

  void configure(
      ClientLevel level,
      Camera root,
      Vec3 position,
      Quaternionf orientation,
      Matrix4fc projection,
      float far,
      PortalSceneViewport viewport,
      PortalEndpoint exit,
      boolean arrival,
      int terrainRadius,
      Matrix4fc viewEffects) {
    float near = PortalSceneFrame.primaryNearPlane();
    this.environmentLevel = level;
    fluid = null;
    environmentPosition = PortalCameraEnvironment.exitSample(exit, position);
    var access = (CameraAccessor) this;
    access.portalix$level(level);
    access.portalix$entity(root.getEntity());
    ((CameraOrientationAccess) (Object) this).portalix$setPose(position, orientation);
    view.configure(position, orientation, projection, near, far, viewport, exit, arrival, terrainRadius, viewEffects);
  }

  @Override
  public FogType getFluidInCamera() {
    // Sky, terrain, fog and shaders all query the same configured eye within a pass.
    if (fluid == null) fluid = sampleFluid();
    return fluid;
  }

  private FogType sampleFluid() {
    if (environmentLevel == null) return FogType.NONE;
    if (PortalCameraEnvironment.inFluidAt(environmentLevel, environmentPosition, FluidTags.WATER)) return FogType.WATER;
    var window = Minecraft.getInstance().getWindow();
    float fov = (float) Math.toDegrees(2 * Math.atan(1 / Math.abs(view.projection.m11())));
    var plane = MinecraftRenderAccess.nearPlane(this, fov, view.near, (float) window.getWidth() / window.getHeight());
    return PortalCameraEnvironment.nearPlaneFog(environmentLevel, environmentPosition, view.exit, plane);
  }

  @Override
  public boolean isInitialized() {
    return true;
  }

  @Override
  public boolean isDetached() {
    return !PortalSceneManager.hidesCameraSource();
  }

  public Frustum getCullFrustum() {
    return view.frustum;
  }

  final void writePortalState(PortalCameraRenderState state) {
    state.xRot = getXRot();
    state.yRot = getYRot();
    state.cullFrustum = view.frustum;
    state.projectionMatrix.set(view.projection);
    state.viewRotationMatrix.set(view.rotation);
    state.depthNear = view.near;
    state.depthFar = view.far;
  }
}
