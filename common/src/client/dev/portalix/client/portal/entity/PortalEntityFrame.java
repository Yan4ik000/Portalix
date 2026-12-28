package dev.portalix.client.portal.entity;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.carry.CarriedBlockHandoff;
import dev.portalix.client.compat.minecraft.EntityRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.PortalEntityPlayback;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalPassagePose;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class PortalEntityFrame {
  private static final double TRIDENT_REACH = 28.0 / 16;

  private PortalEntityFrame() {}

  static List<PortalEntitySlice> firstPerson(Entity entity, List<PortalEntitySlice> slices) {
    var cameraFrame = PortalSceneManager.cameraPath();
    var camera = PortalSceneFrame.currentCameraState();
    boolean portalView = PortalSceneManager.isPortalView();
    var eye = portalView ? camera.pos : MinecraftCamera.position(Minecraft.getInstance());
    return slices.stream().filter(slice -> {
      if (slice.frame().equals(cameraFrame) || slice.bodyBounds(entity, entity.getBoundingBox()).contains(eye))
        return false;
      if (slice.portal() == null) {
        var root = PortalCameraController.currentView();
        return portalView && slice.frame().equals(root == null ? List.of() : root.spacePath());
      }
      // A portal view can see the player protruding from a different pair.
      // Cull against this camera, leaving partial occlusion to the depth buffer.
      return !slice.replica() || camera == null || camera.cullFrustum == null
          || PortalEntityClipMask.replicaInView(slice.portal(), slice.anchor(), camera.pos,
              ((PortalFrustumState) camera.cullFrustum).portalix$cullingMatrix());
    }).toList();
  }

  static void collect(ClientLevel level, DeltaTracker delta, Map<Entity, List<PortalEntitySlice>> slices) {
    boolean linked = !PortalTopology.links(level).isEmpty();
    var client = Minecraft.getInstance();
    var dispatcher = MinecraftRenderAccess.entityDispatcher(client);
    var camera = client.getCameraEntity();
    boolean cameraIncluded = false;
    for (var entity : level.entitiesForRendering()) {
      collect(entity, level, delta, dispatcher, linked, slices);
      cameraIncluded |= entity == camera;
    }
    if (!cameraIncluded && camera != null && camera.level() == level)
      collect(camera, level, delta, dispatcher, linked, slices);
  }

  private static void collect(
      Entity entity,
      ClientLevel level,
      DeltaTracker delta,
      EntityRenderDispatcher dispatcher,
      boolean linked,
      Map<Entity, List<PortalEntitySlice>> slices) {
    float partial =
        delta.getGameTimeDeltaPartialTick(!level.tickRateManager().isEntityFrozen(entity));
    var pose = PortalEntityPlayback.pose(entity, partial);
    if (!linked && pose == null) return;
    var position = entity.position();
    double dx, dy, dz;
    if (pose != null) {
      var rendered = pose.feet();
      dx = rendered.x - position.x;
      dy = rendered.y - position.y;
      dz = rendered.z - position.z;
    } else {
      double tickStart = entity.tickCount - 1;
      double fraction = (tickStart + partial) - tickStart;
      dx = Mth.lerp(fraction, entity.xOld, position.x) - position.x;
      dy = Mth.lerp(fraction, entity.yOld, position.y) - position.y;
      dz = Mth.lerp(fraction, entity.zOld, position.z) - position.z;
    }
    var bounds = EntityRenderAccess.cullingBounds(dispatcher, entity);
    var body = entity.getBoundingBox();
    var carried = PortalixClient.carryController().renderCenter(entity, partial);
    if (carried != null) {
      var shift = carried.subtract(body.getCenter());
      dx = shift.x;
      dy = shift.y;
      dz = shift.z;
    }
    double padding = .5 + PortalEntityModelBounds.itemPadding(entity);
    var history =
        carried == null && pose != null
            ? pose.rewind()
            : List.<PortalLink>of();
    boolean trident = PortalEntityModelBounds.isTrident(entity);
    double reach = trident ? TRIDENT_REACH : padding + .5;
    var model = entity instanceof CarriedBlock ? PortalBodyPose.blockBounds(body) : body;
    if (history.isEmpty() && !nearPortal(level, model, bounds, dx, dy, dz, reach)) return;
    bounds = bounds.minmax(PortalPassagePose.interactionBounds(entity)).inflate(padding);
    if (entity instanceof CarriedBlock) bounds = bounds.minmax(model);
    if (trident)
      bounds = bounds.minmax(PortalEntityModelBounds.tridentShaft(entity, partial));
    else if (PortalEntityModelBounds.isArrow(entity))
      // The fletching reaches .685 blocks from the pivot at the bottom of the box.
      bounds = bounds.minmax(body.expandTowards(0, -.7, 0));
    bounds = bounds.move(dx, dy, dz);
    var interpolatedBounds = bounds;
    var interpolatedAnchor = PortalEntitySlice.anchor(entity, body).add(dx, dy, dz);
    body = body.move(dx, dy, dz);
    var last = EntityPortalState.of(entity).lastCrossing();
    PortalLink preferred =
        !history.isEmpty()
            ? history.getLast().inverse()
            : last == null ? null : last.link().inverse();
    var anchor = interpolatedAnchor;
    for (var link : history) {
      bounds = link.transform().bounds(bounds);
      body = link.transform().bounds(body);
      anchor = link.transform().point(anchor);
    }
    var candidates = PortalTopology.intersecting(
        level, bounds.minmax(body).inflate(PortalAperture.RIM_THICKNESS));
    var selected = PortalAperture.selectIntersectingPortal(candidates, body, bounds, anchor, preferred);
    if (selected != null && candidates.size() > 1 && entity instanceof CarriedBlock block && block.parts() == 2) {
      var other = PortalBodyPose.oppositeOpening(candidates, selected.entrance().endpoint(), anchor);
      if (other != null) {
        var axis = CarriedBlockHandoff.partAxis(block, partial);
        var rotation = PortalBodyPose.rotation(block, partial, null);
        if (rotation != null) {
          var direction = rotation.transform(axis.toVector3f());
          axis = new Vec3(direction.x, direction.y, direction.z);
        }
        for (var link : history) axis = link.transform().vector(axis);
        var face = selected.entrance().endpoint();
        double alignment = axis.dot(face.normal());
        double distance = PortalAperture.signedDistance(face, anchor);
        double opposite = PortalAperture.signedDistance(other.entrance().endpoint(), anchor);
        // The visual axis can still be turning while the upright hull spans both openings.
        // Split the pair when its part centers lie on opposite sides of the midplane.
        if (Math.abs(alignment) > Math.abs(distance - opposite)) {
          int part = alignment > 0 ? 0 : 1;
          var first = PortalEntitySlice.split(history, selected, interpolatedBounds, interpolatedAnchor, part);
          var second = PortalEntitySlice.split(history, other, interpolatedBounds, interpolatedAnchor, 1 - part);
          slices.put(entity, List.of(first.getFirst(), first.getLast(), second.getFirst(), second.getLast()));
          return;
        }
        if (opposite < distance) selected = other;
      }
    }
    if (selected != null || !history.isEmpty())
      slices.put(
          entity,
          PortalEntitySlice.split(history, selected, interpolatedBounds, interpolatedAnchor));
  }

  private static boolean nearPortal(
      ClientLevel level,
      AABB body,
      AABB bounds,
      double dx,
      double dy,
      double dz,
      double padding) {
    double minX = Math.min(body.minX, bounds.minX) - padding + dx;
    double minY = Math.min(body.minY, bounds.minY) - padding + dy;
    double minZ = Math.min(body.minZ, bounds.minZ) - padding + dz;
    double maxX = Math.max(body.maxX, bounds.maxX) + padding + dx;
    double maxY = Math.max(body.maxY, bounds.maxY) + padding + dy;
    double maxZ = Math.max(body.maxZ, bounds.maxZ) + padding + dz;
    double margin = PortalAperture.MAX_APERTURE_EXTENT + PortalAperture.PLANE_EPSILON;
    var entrances = PortalTopology.entrances(level, minX - margin, minZ - margin, maxX + margin, maxZ + margin);
    for (int i = 0; i < entrances.size(); i++) {
      var link = entrances.get(i);
      var portal = link.entrance().endpoint();
      var center = portal.center();
      double extent = (portal.width() + portal.height()) / 2 + PortalAperture.PLANE_EPSILON;
      if (maxX >= center.x - extent
          && minX <= center.x + extent
          && maxY >= center.y - extent
          && minY <= center.y + extent
          && maxZ >= center.z - extent
          && minZ <= center.z + extent) return true;
    }
    return false;
  }
}
