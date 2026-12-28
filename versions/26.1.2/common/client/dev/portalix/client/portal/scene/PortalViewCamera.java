package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.mixin.camera.CameraAccessor;
import dev.portalix.client.portal.camera.CameraOrientationAccess;
import dev.portalix.client.portal.camera.PortalCameraEnvironment;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

abstract class PortalViewCamera extends PortalCameraAdapter {
  final PortalViewProjection view = new PortalViewProjection();
  private final Vector3f forward = new Vector3f();
  private final Vector3f up = new Vector3f();
  private final Vector3f left = new Vector3f();
  private ClientLevel environmentLevel;
  private Vec3 environmentPosition;
  private long environmentTick = Long.MIN_VALUE;

  Vec3 environmentPosition() {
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
    float near = ((CameraAccessor) root).portalix$projection().zNear();
    if (environmentLevel != level || !exit.equals(view.exit)) {
      attributeProbe().reset();
      environmentTick = Long.MIN_VALUE;
    }
    this.environmentLevel = level;
    environmentPosition = PortalCameraEnvironment.exitSample(exit, position);
    setLevel(level);
    setEntity(root.entity());
    ((CameraOrientationAccess) (Object) this).portalix$setPose(position, orientation);
    var access = (CameraAccessor) (Object) this;
    var window = Minecraft.getInstance().getWindow();
    float fov = (float) Math.toDegrees(2 * Math.atan(1 / Math.abs(projection.m11())));
    view.configure(position, orientation, projection, near, far, viewport, exit, arrival, terrainRadius, viewEffects);
    access
        .portalix$projection()
        .setupPerspective(near, view.far, fov, window.getWidth(), window.getHeight());
    orientation.transform(new Vector3f(0, 0, -1), forward);
    orientation.transform(new Vector3f(0, 1, 0), up);
    orientation.transform(new Vector3f(-1, 0, 0), left);
    if (environmentTick != level.getGameTime()) {
      attributeProbe().tick(level, environmentPosition);
      environmentTick = level.getGameTime();
    }
  }

  public FogData extractFog(FogRenderer renderer, DeltaTracker delta, float darkening) {
    var eye = position();
    double radius = PortalSceneManager.fogRadius(Minecraft.getInstance().options.getEffectiveRenderDistance());
    setPosition(environmentPosition);
    FogData fog;
    try {
      fog = setupFog(renderer, (int) Math.ceil(radius), delta, darkening, environmentLevel);
    } finally {
      setPosition(eye);
    }
    float airBeforeExit = (float) eye.distanceTo(environmentPosition);
    fog.environmentalStart += airBeforeExit;
    fog.environmentalEnd += airBeforeExit;
    PortalSceneManager.positionTerrainFog(fog, eye, radius);
    return fog;
  }

  @Override
  final FogType sampleFogType() {
    if (environmentLevel == null) return FogType.NONE;
    if (PortalCameraEnvironment.inFluidAt(environmentLevel, environmentPosition, FluidTags.WATER)) return FogType.WATER;
    var plane = getNearPlane(getFov());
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

  @Override
  public float getFov() {
    return (float) Math.toDegrees(2 * Math.atan(1 / Math.abs(view.projection.m11())));
  }

  @Override
  public Frustum getCullFrustum() {
    return view.frustum;
  }

  @Override
  public Vector3fc forwardVector() {
    return forward;
  }

  @Override
  public Vector3fc upVector() {
    return up;
  }

  @Override
  public Vector3fc leftVector() {
    return left;
  }

  @Override
  public Matrix4f getViewRotationMatrix(Matrix4f output) {
    return output.set(view.rotation);
  }

  @Override
  public Matrix4f getViewRotationProjectionMatrix(Matrix4f output) {
    return output.set(view.projection).mul(view.rotation);
  }

  final void writePortalState(CameraRenderState state) {
    state.initialized = true;
    state.isPanoramicMode = false;
    state.pos = position();
    state.blockPos = blockPosition().immutable();
    state.xRot = xRot();
    state.yRot = yRot();
    state.orientation.set(rotation());
    state.cullFrustum.set(view.frustum);
    state.projectionMatrix.set(view.projection);
    state.viewRotationMatrix.set(view.rotation);
    state.depthFar = view.far;
    state.fogType = sampleFogType();
  }
}
