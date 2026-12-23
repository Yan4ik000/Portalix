package dev.portalix.client.portal.entity;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.EntityRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.client.portal.PortalEntityPlayback;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalPassagePose;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.AABB;

public final class PortalEntityScenes {
  private static final Map<Entity, List<PortalEntitySlice>> SLICES_BY_ENTITY = new IdentityHashMap<>();
  private static final Set<Entity> VIEW_ENTITIES = new HashSet<>();
  private static volatile Set<Entity> visibleEntities = Set.of();

  private PortalEntityScenes() {}

  public static void clear() {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    visibleEntities = Set.of();
    PortalEntityModelBounds.reload();
  }

  public static List<PortalLink> frame(Entity entity) {
    var slices = SLICES_BY_ENTITY.get(entity);
    return slices == null ? List.of() : slices.getFirst().frame();
  }

  public static void beginFrame(ClientLevel level, DeltaTracker delta) {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    boolean linked = !PortalTopology.links(level).isEmpty();
    var client = Minecraft.getInstance();
    var dispatcher = MinecraftRenderAccess.entityDispatcher(client);
    var camera = client.getCameraEntity();
    boolean cameraIncluded = false;
    for (var entity : level.entitiesForRendering()) {
      collectFrame(entity, level, delta, dispatcher, linked);
      cameraIncluded |= entity == camera;
    }
    if (!cameraIncluded && camera != null && camera.level() == level)
      collectFrame(camera, level, delta, dispatcher, linked);
  }

  private static void collectFrame(
      Entity entity,
      ClientLevel level,
      DeltaTracker delta,
      EntityRenderDispatcher dispatcher,
      boolean linked) {
    var motion = EntityPortalState.of(entity);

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
    double reach = entity instanceof ThrownTrident ? PortalEntityModelBounds.TRIDENT_REACH : padding + .5;
    if (history.isEmpty() && !nearPortal(level, body, bounds, dx, dy, dz, reach)) return;
    bounds = bounds.minmax(PortalPassagePose.interactionBounds(entity)).inflate(padding);
    if (entity instanceof ThrownTrident trident)
      bounds = bounds.minmax(PortalEntityModelBounds.tridentShaft(trident, partial));
    else if (entity instanceof AbstractArrow)
      // The fletching reaches .685 blocks from the pivot at the bottom of the box.
      bounds = bounds.minmax(body.expandTowards(0, -.7, 0));
    bounds = bounds.move(dx, dy, dz);
    var interpolatedBounds = bounds;
    var interpolatedAnchor = PortalEntitySlice.anchor(entity, body).add(dx, dy, dz);
    body = body.move(dx, dy, dz);
    var last = motion.lastCrossing();
    PortalLink preferred =
        !history.isEmpty()
            ? history.getLast().inverse()
            : last == null ? null : last.link().inverse();
    var projectedAnchor = interpolatedAnchor;
    for (var link : history) {
      bounds = link.transform().bounds(bounds);
      body = link.transform().bounds(body);
      projectedAnchor = link.transform().point(projectedAnchor);
    }
    var anchor = projectedAnchor;
    var candidates = PortalTopology.intersecting(
        level, bounds.minmax(body).inflate(PortalAperture.RIM_THICKNESS));
    Predicate<PortalLink> facesAnchor =
        link -> PortalAperture.signedDistance(link.entrance().endpoint(), anchor) >= 0;
    var selected = PortalAperture.selectIntersectingPortal(
        candidates, body, anchor, preferred, facesAnchor);
    if (selected == null)
      selected = PortalAperture.selectIntersectingPortal(
          candidates, bounds, anchor, preferred, facesAnchor);
    if (selected != null || !history.isEmpty())
      SLICES_BY_ENTITY.put(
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

  static void seen(Entity entity) {
    if (PortalSceneManager.isPortalView() || isManaged(entity)) VIEW_ENTITIES.add(entity);
  }

  public static boolean isManaged(Entity entity) {
    return SLICES_BY_ENTITY.containsKey(entity);
  }

  public static boolean visibleThroughPortal(Entity entity) {
    return visibleEntities.contains(entity);
  }

  public static void endFrame() {
    visibleEntities = Set.copyOf(VIEW_ENTITIES);
  }

  static List<PortalEntitySlice> slices(Entity entity) {
    var slices = SLICES_BY_ENTITY.get(entity);
    if (slices == null)
      slices =
          List.of(
              new PortalEntitySlice(
                  List.of(),
                  null,
                  entity.getBoundingBox(),
                  false,
                  PortalEntitySlice.anchor(entity, entity.getBoundingBox()),
                  -1));
    if (!isFirstPersonEntity(entity) || IrisShaders.shadowPass()) return slices;
    var cameraFrame = PortalSceneManager.cameraPath();
    var root = PortalCameraController.currentView();
    var rootFrame = root == null ? List.<PortalLink>of() : root.spacePath();
    var camera = PortalSceneFrame.cameraState();
    var cameraPosition =
        camera == null ? MinecraftRenderAccess.camera(Minecraft.getInstance()).getPosition() : camera.pos;
    var view = PortalSceneManager.path();
    return slices.stream()
        .filter(slice -> slice.visibleInFirstPerson(rootFrame, cameraFrame, view, cameraPosition, entity))
        .toList();
  }

  private static boolean isFirstPersonEntity(Entity entity) {
    var client = Minecraft.getInstance();
    return entity == client.getCameraEntity() && client.options.getCameraType().isFirstPerson();
  }

  public static boolean visibleSlice(Entity entity, Frustum frustum) {
    return slices(entity).stream().anyMatch(slice -> frustum.isVisible(slice.bounds()));
  }
}
