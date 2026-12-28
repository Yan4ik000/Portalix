package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.client.portal.clip.PortalFrustumPlanes;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.portal.PortalViewLimits;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class PortalViewProjection {
  final Matrix4f rotation = new Matrix4f();
  final Matrix4f projection = new Matrix4f();
  private final Matrix4f culling = new Matrix4f();
  private final Matrix4f rasterCulling = new Matrix4f();
  Frustum frustum;
  Frustum renderFrustum;
  float near;
  float far;
  boolean arrival;
  PortalEndpoint exit;
  private int terrainRadius;
  private Vec3 preparationCell;
  private Vec3 extractedPosition;
  private Vec3 extractedPreparationCell;
  private PortalEndpoint extractedExit;
  private boolean extractedArrival;
  private int extractedRadius;
  private final Matrix4f extractedView = new Matrix4f();
  private final Matrix4f extractedCulling = new Matrix4f();
  private final Matrix4f extractedRasterCulling = new Matrix4f();
  long visibilityRevision;

  boolean fullScreenRender() {
    // Applying a full-screen viewport can turn the projection's -0.0 into +0.0.
    return arrival && rasterCulling.equals(culling, 0);
  }

  boolean frustumChanged(Vec3 position) {
    return !(position.equals(extractedPosition)
        && exit.equals(extractedExit)
        && arrival == extractedArrival
        && terrainRadius == extractedRadius
        && rotation.equals(extractedView)
        && culling.equals(extractedCulling)
        && rasterCulling.equals(extractedRasterCulling));
  }

  boolean consumeTerrainPreparationChange(Vec3 position) {
    if (!frustumChanged(position)) return false;
    boolean preparationChanged = preparationCell == null
        || !preparationCell.equals(extractedPreparationCell)
        || !exit.equals(extractedExit)
        || arrival != extractedArrival
        || terrainRadius != extractedRadius
        || !rotation.equals(extractedView)
        || !culling.equals(extractedCulling);
    extractedPosition = position;
    extractedPreparationCell = preparationCell;
    extractedExit = exit;
    extractedArrival = arrival;
    extractedRadius = terrainRadius;
    extractedView.set(rotation);
    extractedCulling.set(culling);
    extractedRasterCulling.set(rasterCulling);
    visibilityRevision++;
    return preparationChanged;
  }

  void configure(
      Vec3 position,
      Quaternionf orientation,
      Matrix4fc projection,
      float near,
      float far,
      PortalSceneViewport viewport,
      PortalEndpoint exit,
      boolean arrival,
      int terrainRadius,
      Matrix4fc viewEffects) {
    this.near = near;
    this.exit = exit;
    this.arrival = arrival;
    this.terrainRadius = terrainRadius;
    preparationCell = arrival && PortalTerrainBackend.usesVanillaChunkEvents()
        ? PortalFrustumPlanes.preparationCell(position)
        : null;
    float portalFar = PortalViewHorizon.farPlane(exit, position, terrainRadius, far);
    boolean zeroToOne = MinecraftRenderAccess.zeroToOneDepth();
    rotation.rotation(new Quaternionf(orientation).conjugate());
    if (viewEffects != null) rotation.mulLocal(viewEffects);
    this.projection.set(projection);
    if (portalFar > far) {
      if (projection.m32() > 0)
        PortalSceneViewport.setProjectionDepth(this.projection, portalFar, near, zeroToOne);
      else PortalSceneViewport.setProjectionDepth(this.projection, near, portalFar, zeroToOne);
    }
    this.far = portalFar;

    Matrix4f cull = PortalSceneViewport.cullingProjection(projection, near, portalFar, zeroToOne);
    var raster = viewport == null ? new Matrix4f(cull) : viewport.projection(cull);
    rasterCulling.set(raster);
    var windowDirection = new Vector3f(raster.m20() / raster.m00(), raster.m21() / raster.m11(), -1);
    orientation.transform(windowDirection).normalize();
    var terrain = new PortalTerrainWindow(SectionPos.of(PortalViewLimits.origin(exit)), terrainRadius);
    renderFrustum = new Frustum(rotation, raster);
    ((PortalFrustumState) renderFrustum).portalix$terrainWindow(terrain);
    ((PortalFrustumState) renderFrustum)
        .portalix$aperture(windowDirection, PortalCullPlane.of(exit));
    renderFrustum.prepare(position.x, position.y, position.z);
    culling.set(arrival ? cull : raster);
    if (arrival) {
      frustum = new Frustum(rotation, cull);
      ((PortalFrustumState) frustum).portalix$terrainWindow(terrain);
      var direction = new Vector3f(cull.m20() / cull.m00(), cull.m21() / cull.m11(), -1);
      orientation.transform(direction).normalize();
      ((PortalFrustumState) frustum).portalix$aperture(direction, null);
      ((PortalFrustumState) frustum).portalix$preparationCell(preparationCell);
      frustum.prepare(position.x, position.y, position.z);
    } else frustum = renderFrustum;
  }
}
