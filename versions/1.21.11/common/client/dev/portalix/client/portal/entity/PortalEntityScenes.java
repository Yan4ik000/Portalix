package dev.portalix.client.portal.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.EntityRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.client.portal.PortalEntityPlayback;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalItemRotation;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.traversal.PortalProjectileRotation;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

public final class PortalEntityScenes {
  private static final Map<Entity, List<PortalEntitySlice>> SLICES_BY_ENTITY = new IdentityHashMap<>();
  private static final Set<Entity> VIEW_ENTITIES = new HashSet<>();
  private static volatile Set<Entity> visibleEntities = Set.of();

  private PortalEntityScenes() {}

  public static void clear() {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    visibleEntities = Set.of();
    PortalEntityClipping.clear();
    PortalEntityModelBounds.reload();
  }

  public static List<PortalLink> frame(Entity entity) {
    var slices = SLICES_BY_ENTITY.get(entity);
    return slices == null ? List.of() : slices.getFirst().frame();
  }

  public static void beginFrame(ClientLevel level, DeltaTracker delta) {
    SLICES_BY_ENTITY.clear();
    VIEW_ENTITIES.clear();
    PortalEntityClipping.clear();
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

  public static EntityRenderState extractWorld(EntityRenderDispatcher dispatcher, Entity entity,
      float partial, Operation<EntityRenderState> original) {
    var state = PortalSceneManager.isPortalView() && entity == Minecraft.getInstance().player
        ? dispatcher.getRenderer(entity).createRenderState(entity, partial)
        : original.call(dispatcher, entity, partial);
    onEntityExtracted(entity, state, partial);
    return state;
  }

  private static void onEntityExtracted(Entity entity, EntityRenderState state, float partial) {
    var pose = PortalEntityPlayback.pose(entity, partial);
    if (pose != null
        && !PortalixClient.carryController().predicted(entity)) {
      var position = pose.feet();
      state.x = position.x;
      state.y = position.y;
      state.z = position.z;
    }
    var view = PortalSceneManager.path();
    if (!view.isEmpty()) {
      PortalEntityShadows.clipFloor(state, view.getLast().exit().endpoint());
      VIEW_ENTITIES.add(entity);
    } else if (isManaged(entity)) VIEW_ENTITIES.add(entity);
    var presentation = (PortalEntityRenderStateAccess) state;
    var modelRotation =
        entity instanceof ItemEntity item
            ? PortalItemRotation.modelRotation(item, partial)
            : PortalProjectileRotation.modelRotation(entity, partial);
    if (modelRotation != null && modelRotation.equals(new Quaternionf(), 1e-6f))
      modelRotation = null;
    presentation.portalix$modelRotation(modelRotation);
    presentation.portalix$carryRotation(
        PortalixClient.carryController().renderRotation(entity, partial));
    if (PortalPassagePose.compact(entity)) {
      var dimensions = PortalPassagePose.interactionDimensions(entity);
      state.boundingBoxWidth = dimensions.width();
      state.boundingBoxHeight = dimensions.height();
      state.eyeHeight = dimensions.eyeHeight();
    }
    if (!isManaged(entity)
        && presentation.portalix$carryRotation() == null
        && !isFirstPersonEntity(entity)) {
      presentation.portalix$slices(null);
      return;
    }
    var client = Minecraft.getInstance();
    var access = (EntityRendererAccessor) MinecraftRenderAccess.entityDispatcher(client).getRenderer(entity);
    var probe =
        entity.getLightProbePosition(1).subtract(entity.position()).add(state.x, state.y, state.z);
    var camera = MinecraftRenderAccess.camera(client).position();
    boolean projectShadow = !IrisShaders.shadowPass() && IrisShaders.vanillaEntityShadows();
    presentation.portalix$slices(
        slices(entity).stream()
            .map(
                slice -> {
                  if (projectShadow && slice.projectsShadow(entity))
                    slice =
                        slice.withShadow(
                            PortalEntityShadows.extract(
                                access,
                                state,
                                entity.level(),
                                slice.position(new Vec3(state.x, state.y, state.z)),
                                camera, slice.replica() ? slice.portal() : null,
                                view.isEmpty() ? null : view.getLast().exit().endpoint()));
                  if (slice.portal() == null) return slice;
                  var point = slice.position(probe);
                  double distance = PortalAperture.signedDistance(slice.portal(), point);

                  point = point.add(slice.portal().normal().scale(Math.max(0, .001 - distance)));
                  var position = BlockPos.containing(point);
                  return slice.withLight(
                      MinecraftRenderAccess.packLight(
                          access.portalix$blockLight(entity, position),
                          access.portalix$skyLight(entity, position)));
                })
            .toList());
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

  private static List<PortalEntitySlice> slices(Entity entity) {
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
        camera == null ? MinecraftRenderAccess.camera(Minecraft.getInstance()).position() : camera.pos;
    var view = PortalSceneManager.path();
    return slices.stream()
        .filter(slice -> slice.visibleInFirstPerson(rootFrame, cameraFrame, view, cameraPosition, entity))
        .toList();
  }

  private static boolean isFirstPersonEntity(Entity entity) {
    var client = Minecraft.getInstance();
    return entity == client.getCameraEntity() && client.options.getCameraType().isFirstPerson();
  }

  static void extractParts(
      Frustum frustum, DeltaTracker delta, BiConsumer<Entity, EntityRenderState> add) {
    var client = Minecraft.getInstance();
    var dispatcher = MinecraftRenderAccess.entityDispatcher(client);
    for (var entry : SLICES_BY_ENTITY.entrySet()) {
      var entity = entry.getKey();
      if (IrisShaders.shadowPass() && entity.isSpectator()) continue;
      if (slices(entity).stream().noneMatch(slice -> frustum.isVisible(slice.bounds()))) continue;
      float partial =
          delta.getGameTimeDeltaPartialTick(!client.level.tickRateManager().isEntityFrozen(entity));
      // A projected local player has its own world state, independent of the GUI player.
      var state = entity == client.player ? dispatcher.getRenderer(entity).createRenderState(entity, partial)
          : dispatcher.extractEntity(entity, partial);
      onEntityExtracted(entity, state, partial);
      var presentation = (PortalEntityRenderStateAccess) state;
      presentation.portalix$slices(
          presentation.portalix$slices().stream()
              .filter(slice -> frustum.isVisible(slice.bounds()))
              .toList());
      add.accept(entity, state);
    }
  }

  @FunctionalInterface
  interface SliceSubmitter {
    void submit(Vec3 cameraPosition, Quaternionf cameraOrientation, float pitch, float yaw);
  }

  static void submitSlices(
      EntityRenderState state,
      List<PortalEntitySlice> slices,
      Vec3 cameraPosition,
      Quaternionfc cameraOrientation,
      PoseStack poses,
      SubmitNodeCollector collector,
      SliceSubmitter submitter) {
    var presentation = (PortalEntityRenderStateAccess) state;
    for (var slice : slices) {
      var position = slice.position(new Vec3(state.x, state.y, state.z)).subtract(cameraPosition);
      var rotation = slice.rotation();
      var carriedRotation = presentation.portalix$carryRotation();
      if (carriedRotation != null) rotation.mul(carriedRotation);
      var display = state instanceof DisplayEntityRenderState value ? value : null;
      float displayX = display == null ? 0 : display.cameraXRot;
      float displayY = display == null ? 0 : display.cameraYRot;
      int originalLight = state.lightCoords;
      var originalShadow = slice.replica() || slice.shadow() != null
          ? List.copyOf(state.shadowPieces) : null;
      poses.pushPose();
      try {
        poses.translate(position.x, position.y, position.z);
        EntityRenderAccess.rotate(poses, rotation);

        var localPosition = cameraPosition;
        Quaternionf localOrientation = null;
        float pitch = 0;
        float yaw = 0;
        if (!slice.frame().isEmpty() || carriedRotation != null) {
          localOrientation = rotation.conjugate().mul(cameraOrientation);
          for (var link : slice.frame().reversed())
            localPosition = link.transform().inverse().point(localPosition);
          if (carriedRotation != null) {
            var anchor = new Vec3(state.x, state.y, state.z);
            var relative =
                carriedRotation
                    .conjugate(new Quaternionf())
                    .transform(localPosition.subtract(anchor).toVector3f());
            localPosition = anchor.add(relative.x, relative.y, relative.z);
          }
          var forward = localOrientation.transform(new Vector3f(0, 0, -1));
          pitch = (float) Math.toDegrees(Math.atan2(-forward.y, Math.hypot(forward.x, forward.z)));
          yaw = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
        }
        PortalEntityClipping.begin(slice);
        if (slice.light() >= 0) state.lightCoords = slice.light();
        if (originalShadow != null) state.shadowPieces.clear();
        submitter.submit(localPosition, localOrientation, pitch, yaw);
      } finally {
        state.lightCoords = originalLight;
        if (originalShadow != null) {
          state.shadowPieces.clear();
          state.shadowPieces.addAll(originalShadow);
        }
        if (display != null) {
          display.cameraXRot = displayX;
          display.cameraYRot = displayY;
        }
        PortalEntityClipping.end();
        poses.popPose();
      }
      try {
        if (slice.shadow() != null && !slice.shadow().pieces().isEmpty()) {
          PortalEntityClipping.beginShadow(slice);
          poses.pushPose();
          try {
            poses.translate(position.x, position.y, position.z);
            collector.submitShadow(poses, slice.shadow().radius(), slice.shadow().pieces());
          } finally {
            poses.popPose();
          }
        }
      } finally {
        PortalEntityClipping.end();
      }
    }
  }
}
