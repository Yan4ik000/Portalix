package dev.portalix.client.portal.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import dev.portalix.client.portal.PortalEntityPlayback;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.geometry.PortalAperture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class PortalEntityRenderHooks {
  private PortalEntityRenderHooks() {}

  public record Projection(Entity entity, Vec3 feet, Quaternionf rotation, PortalEntitySlice slice,
      MultiBufferSource buffers) {}

  private static Projection current;

  public static Projection projection(Entity entity) {
    return current != null && current.entity() == entity ? current : null;
  }

  public static void render(EntityRenderDispatcher dispatcher, Entity entity, Vec3 eye,
      double x, double y, double z, float yaw, float partial, PoseStack poses,
      MultiBufferSource buffers, int light, Operation<Void> original) {
    var carried = PortalixClient.carryController().renderCenter(entity, partial);
    var orientation = PortalixClient.carryController().renderRotation(entity, partial);
    var playback = PortalEntityPlayback.pose(entity, partial);
    if (!PortalEntityScenes.isManaged(entity) && orientation == null && carried == null && playback == null) {
      PortalEntityScenes.seen(entity);
      original.call(dispatcher, entity, x, y, z, yaw, partial, poses, buffers, light);
      return;
    }
    var feet = carried != null ? carried.subtract(0, entity.getBbHeight() * .5, 0)
        : playback != null ? playback.feet() : eye.add(x, y, z);
    var view = PortalSceneFrame.currentCameraState();
    for (var slice : PortalEntityScenes.slices(entity)) {
      if (!IrisShaders.shadowPass() && view != null && PortalEntityScenes.isManaged(entity)
          && !PortalSceneManager.entityFrustum(view.cullFrustum).isVisible(slice.bounds())) continue;
      PortalEntityScenes.seen(entity);
      var projected = slice.position(feet);
      var offset = projected.subtract(eye);
      var rotation = slice.rotation();
      if (orientation != null) rotation.mul(orientation);
      var mask = slice.portal() == null ? null
          : new PortalEntityClipMask(slice.portal(), slice.anchor(), slice.replica(), slice.oval(), false);
      int packed = light(dispatcher, entity, feet, slice, light);
      var previous = current;
      var camera = dispatcher.cameraOrientation();
      poses.pushPose();
      try {
        current = new Projection(entity, projected, rotation, slice, buffers);
        poses.translate(offset.x, offset.y, offset.z);
        poses.mulPose(rotation);
        dispatcher.overrideCameraOrientation(rotation.conjugate(new Quaternionf()).mul(camera));
        // Buffers in 1.21.1 outlive the renderer call. Flush either side of a mask change.
        if (mask != null) flush(buffers);
        PortalClipping.withEntity(mask, () -> {
          original.call(dispatcher, entity, 0.0, 0.0, 0.0, yaw, partial, poses, buffers, packed);
          if (mask != null) flush(buffers);
        });
      } finally {
        dispatcher.overrideCameraOrientation(camera);
        poses.popPose();
        current = previous;
      }
    }
  }

  public static void flush(MultiBufferSource buffers) {
    if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch();
    else if (buffers instanceof OutlineBufferSource outlines) {
      Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
      outlines.endOutlineBatch();
    }
  }

  private static int light(EntityRenderDispatcher dispatcher, Entity entity, Vec3 feet,
      PortalEntitySlice slice, int fallback) {
    if (slice.portal() == null) return fallback;
    var probe = entity.getLightProbePosition(1).subtract(entity.position()).add(feet);
    var point = slice.position(probe);
    double distance = PortalAperture.signedDistance(slice.portal(), point);
    var pos = BlockPos.containing(point.add(slice.portal().normal().scale(Math.max(0, .001 - distance))));
    var access = (EntityRendererAccessor) dispatcher.getRenderer(entity);
    return LightTexture.pack(access.portalix$blockLight(entity, pos), access.portalix$skyLight(entity, pos));
  }

  public static boolean castsShadow(Projection projection) {
    if (IrisShaders.shadowPass() || !IrisShaders.vanillaEntityShadows()) return false;
    var slice = projection.slice();
    return !slice.replica() || slice.projectsShadow(projection.entity());
  }

  public static double shadowFloor() {
    var view = PortalSceneManager.path();
    double floor = view.isEmpty() ? Double.NEGATIVE_INFINITY : floor(view.getLast().exit().endpoint());
    if (current != null && current.slice().replica())
      floor = Math.max(floor, floor(current.slice().portal()));
    return floor;
  }

  private static double floor(PortalEndpoint portal) {
    return portal.normal().y == 1
        ? portal.center().y + PortalAperture.PLANE_EPSILON : Double.NEGATIVE_INFINITY;
  }
}
