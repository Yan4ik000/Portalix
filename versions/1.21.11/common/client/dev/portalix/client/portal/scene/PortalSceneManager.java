package dev.portalix.client.portal.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.iris.IrisPortalScene;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftSceneRenderer;
import dev.portalix.client.compat.minecraft.VanillaSceneTerrain;
import dev.portalix.client.portal.PortalMousePicking;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.portal.scene.PortalSurfaceTransitions.Surface;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.client.portal.terrain.PortalOcclusionOpenings;
import dev.portalix.client.portal.terrain.PortalViewIndicesAccess;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.network.portal.PortalCameraViewDemandPayload;
import dev.portalix.network.portal.PortalRecursiveViewDemandPayload;
import dev.portalix.network.portal.PortalViewBatchPayload;
import dev.portalix.network.portal.PortalViewDemandPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector4f;

@SuppressWarnings("try")
public final class PortalSceneManager {
  private static final PortalScreenVisibility VISIBILITY = new PortalScreenVisibility();
  private static final int INITIAL_VIEW_CAPACITY = 2;
  private static final int IDLE_VIEW_CAPACITY = 4;
  // Newly constructed, unbound spare renderers waiting for first assignment.
  private static final ArrayDeque<PortalRenderScene> PREPARED_SCENES = new ArrayDeque<>();
  // Active scenes currently bound to a portal route.
  private static final Map<List<PortalLink>, PortalRenderScene> SCENES = new HashMap<>();
  private static final PortalParticleViews PARTICLE_VIEWS = new PortalParticleViews();
  private static final PortalSurfaceTransitions SURFACE_TRANSITIONS = new PortalSurfaceTransitions();
  private static final Map<Surface, PortalRenderScene> IMAGES = new HashMap<>();
  private static final List<PortalRenderScene> RENDER_ORDER = new ArrayList<>();
  // Detached scenes retaining cached terrain/GPU state for fast reuse.
  private static final List<PortalRenderScene> IDLE_SCENES = new ArrayList<>();
  private static List<PortalScenePlanner.View> plannedViews = List.of();
  private static ClientLevel level;
  private static boolean pipelinesWarmed;
  private static volatile ConcurrentLinkedQueue<SectionRenderDispatcher.RenderSection> terrainUpdates;
  private static volatile ConcurrentLinkedQueue<CompiledSectionMesh> terrainReleases;
  private static PortalRenderScene activeScene;
  private static Camera primaryCamera;
  private static final TerrainWorkCameras NO_TERRAIN_WORK_CAMERAS = new TerrainWorkCameras(new Vec3[0]);
  private static volatile TerrainWorkCameras terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
  private static final Matrix4f renderProjection = new Matrix4f();

  private record ViewDemand(List<PortalLink> frame, Set<List<PortalLink>> routes,
      int detachedDistance, List<PortalLink> waitingPath) {
    PortalViewDemandPayload payload() {
      return new PortalViewDemandPayload(frame.stream().map(PortalLinkId::fromLink).toList(),
          routes.stream().map(route -> route.stream().map(PortalLinkId::fromLink).toList()).toList());
    }

    PortalCameraViewDemandPayload cameraPayload() {
      return new PortalCameraViewDemandPayload(payload(), detachedDistance,
          waitingPath.stream().map(PortalLinkId::fromLink).toList());
    }
  }

  private static ViewDemand sentViews;

  private static PortalLink remoteView() {
    if (activeScene != null) return activeScene.link();
    var frame = cameraFrame();
    return frame.isEmpty() ? null : frame.getLast();
  }

  public static Vec3 terrainOrigin(Vec3 eye) {
    var view = remoteView();
    if (view == null) return eye;
    return PortalViewLimits.origin(view.exit().endpoint());
  }

  public static boolean limitedTerrain() {
    int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
    return remoteView() != null || PortalViewHorizon.terrainRadius(null, limit) < limit;
  }

  public static int terrainRadius() {
    int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
    return terrainRadius(activeScene, limit);
  }

  static int terrainRadius(PortalRenderScene scene, int limit) {
    return scene == null ? (int) Math.ceil(PortalViewHorizon.primaryViewFogRadius(terrainView(null), limit))
        : (int) Math.ceil(scene.fogRadius(limit));
  }

  static double targetFogRadius(PortalRenderScene scene, int limit) {
    double radius = PortalViewHorizon.fogRadius(terrainView(scene), limit);
    return scene == null ? radius : PortalViewHorizon.recursiveFogRadius(radius, scene.path.size() - 1);
  }

  private static PortalLink terrainView(PortalRenderScene scene) {
    return PortalViewHorizon.terrainView(cameraFrame(), scene == null ? List.of() : scene.path);
  }

  public static double fogRadius(int limit) {
    return activeScene == null ? PortalViewHorizon.primaryViewFogRadius(terrainView(null), limit)
        : activeScene.fogRadius(limit);
  }

  public static void positionTerrainFog(FogData fog, Vec3 eye, double radius) {
    var atmosphere = PortalAtmosphere.at(eye, radius);
    fog.renderDistanceStart = atmosphere.position(fog.renderDistanceStart);
    fog.renderDistanceEnd = atmosphere.position(fog.renderDistanceEnd);
  }

  public static FogData viewFog() {
    if (activeScene != null) return PortalSceneFrame.sceneState(activeScene).fogData;
    var primary = PortalSceneFrame.primaryState();
    if (primary == null || remoteView() == null && !PortalViewHorizon.transitioning()) return null;
    return primary.fogData;
  }

  public static void invalidateViewDemand() {
    sentViews = null;
  }

  private static List<PortalLink> cameraFrame() {
    var view = PortalCameraController.currentView();
    return view == null ? List.of() : view.spacePath();
  }

  private static void requestViews() {
    boolean batches = ClientNetworking.canServerReceive(PortalViewBatchPayload.TYPE);
    boolean recursiveDemand = batches || ClientNetworking.canServerReceive(PortalRecursiveViewDemandPayload.TYPE);
    boolean cameraDemand = recursiveDemand || ClientNetworking.canServerReceive(PortalCameraViewDemandPayload.TYPE);
    if (!cameraDemand && !ClientNetworking.canServerReceive(PortalViewDemandPayload.TYPE)) return;
    var routes = new LinkedHashSet<List<PortalLink>>();
    for (var view : plannedViews.reversed()) {
      if (view.bounds() == null) continue;
      if (!recursiveDemand && view.path().size() > PortalViewDemandPayload.LEGACY_MAX_VIEW_PATH) continue;
      routes.add(view.path());
      if (!batches && routes.size() == PortalViewDemandPayload.LEGACY_MAX_ROUTES) break;
    }
    var requested = new ViewDemand(cameraFrame(), routes,
        cameraDemand ? PortalCameraController.requestedBoom() : 0,
        cameraDemand ? PortalCameraController.waitingPath() : List.of());
    // Send with the movement that produced this rendered frame, before another client tick advances it.
    if (requested.equals(sentViews)) return;
    if (batches) PortalViewBatchPayload.send(requested.cameraPayload(), ClientNetworking::sendToServer);
    else if (recursiveDemand) ClientNetworking.sendToServer(new PortalRecursiveViewDemandPayload(requested.cameraPayload()));
    else ClientNetworking.sendToServer(cameraDemand ? requested.cameraPayload() : requested.payload());
    sentViews = requested;
  }

  private PortalSceneManager() {}

  public static TerrainWorkCameras terrainWorkCameras() {
    return terrainWorkCameras;
  }

  public static final class TerrainWorkCameras {
    private final Vec3[] positions;

    private TerrainWorkCameras(Vec3[] positions) {
      this.positions = positions;
    }

    public boolean isEmpty() {
      return positions.length == 0;
    }

    public double distanceSquared(BlockPos origin) {
      double distance = Double.MAX_VALUE;
      for (var position : positions) distance = Math.min(distance, origin.distToCenterSqr(position));
      return distance;
    }
  }

  /** Returns the active portal scene camera, or {@code null} while rendering the primary view. */
  public static Camera camera() {
    return activeScene == null ? null : activeScene.camera;
  }

  public static Vec3 environmentPosition() {
    if (activeScene != null) return activeScene.camera.environmentPosition();
    var view = PortalCameraController.currentView();
    return view == null || view.spacePath().isEmpty() && !PortalCameraController.active()
        ? null
        : view.position();
  }

  public static boolean consumeTerrainPreparationChange() {
    return activeScene.camera.consumeTerrainPreparationChange();
  }

  public static long visibilityRevision() {
    return activeScene.camera.visibilityRevision();
  }

  public static RenderTarget target() {
    return activeScene == null ? null : activeScene.rendering.target();
  }

  public static MappableRingBuffer postProcessBuffer(
      PostPass pass, String name, MappableRingBuffer primary) {
    if (activeScene == null) return primary;

    return activeScene.rendering.postProcessBuffer(pass, name, primary);
  }

  static PortalRenderScene activeScene() {
    return activeScene;
  }

  public static boolean isPortalView() {
    return activeScene != null;
  }

  public static List<PortalLink> path() {
    return activeScene == null ? List.of() : activeScene.path;
  }

  public static void terrainChanged(SectionRenderDispatcher.RenderSection section) {
    var updates = terrainUpdates;
    if (updates != null) updates.add(section);
  }

  public static void terrainMeshReleased(CompiledSectionMesh mesh) {
    var releases = terrainReleases;
    if (releases != null) releases.add(mesh);
  }

  public static boolean hasPendingTerrainChanges() {
    var updates = terrainUpdates;
    return updates != null && !updates.isEmpty();
  }

  public static void invalidateTerrainPreparation() {
    PortalTerrainBackend.invalidatePrimaryDemand();
    for (var scene : SCENES.values()) scene.terrainComplete = false;
    for (var scene : IDLE_SCENES) scene.terrainComplete = false;
  }

  public static void invalidateTerrainPreparation(LevelRenderer renderer) {
    for (var scene : SCENES.values())
      if (scene.renderer == renderer) scene.terrainComplete = false;
    for (var scene : IDLE_SCENES)
      if (scene.renderer == renderer) scene.terrainComplete = false;
  }

  public static void invalidateTerrainPreparation(int x, int y, int z) {
    PortalTerrainBackend.invalidatePrimaryDemand();
    for (var scene : SCENES.values()) scene.terrainChanged(x, y, z);
    for (var scene : IDLE_SCENES) scene.terrainChanged(x, y, z);
  }

  public static void publishTerrainChanges() {
    var primary = Minecraft.getInstance().levelRenderer;
    var updates = terrainUpdates;
    var sections = VanillaSceneTerrain.sectionStorage(primary);
    var releases = terrainReleases;
    boolean changed = false;
    CompiledSectionMesh mesh;
    while (releases != null && (mesh = releases.poll()) != null) {
      changed = true;
      ((PortalViewIndicesAccess) primary).portalix$indices().release(mesh);
      for (var scene : SCENES.values())
        ((PortalViewIndicesAccess) scene.renderer).portalix$indices().release(mesh);
      for (var scene : IDLE_SCENES)
        ((PortalViewIndicesAccess) scene.renderer).portalix$indices().release(mesh);
    }
    SectionRenderDispatcher.RenderSection section;
    while (updates != null && (section = updates.poll()) != null) {
      if (sections == null || sections.getExisting(section.getSectionNode()) != section) continue;
      changed = true;
      long node = section.getSectionNode();
      int x = SectionPos.x(node), y = SectionPos.y(node), z = SectionPos.z(node);
      MinecraftRenderAccess.occlusionGraph(primary).schedulePropagationFrom(section);
      for (var scene : SCENES.values()) {
        scene.terrainChanged(x, y, z);
        scene.rendering.terrainChanged(section);
      }
      for (var scene : IDLE_SCENES) {
        scene.terrainChanged(x, y, z);
        scene.rendering.terrainChanged(section);
      }
    }
    if (changed) PortalTerrainBackend.invalidatePrimaryDemand();
  }

  public static boolean terrainOnly() {
    return activeScene != null && !activeScene.drawsImage;
  }

  public static boolean arrivalView() {
    return activeScene != null && activeScene.camera.arrival();
  }

  public static Frustum entityFrustum(Frustum ordinary) {
    return activeScene == null || IrisShaders.shadowPass()
        ? ordinary
        : activeScene.camera.renderFrustum();
  }

  public static Frustum renderFrustum() {
    return activeScene == null ? null : activeScene.camera.renderFrustum();
  }

  public static boolean isActiveView(LevelRenderer renderer) {
    for (var scene : SCENES.values()) if (scene.renderer == renderer) return true;
    return false;
  }

  public static double particleDistance(double distance, double x, double y, double z) {
    return PARTICLE_VIEWS.distanceSquared(distance, x, y, z);
  }

  public static boolean hasRenderedView(PortalLink link) {
    return SCENES.values().stream()
        .anyMatch(
            scene ->
                scene.destinationReady
                    && (scene.link().equals(link) || scene.link().equals(link.inverse())));
  }

  public static boolean hidesCameraSource() {
    var source = new ArrayList<PortalLink>();
    if (activeScene != null && activeScene.camera.entity() != null)
      for (var change : PortalEntityScenes.frame(activeScene.camera.entity()))
        PortalRoutes.append(source, change);
    return (activeScene == null
            || activeScene.camera.entity() != null && cameraPath().equals(source))
        && Minecraft.getInstance().options.getCameraType().isFirstPerson();
  }

  public static List<PortalLink> cameraPath() {
    List<PortalLink> path = new ArrayList<>();
    var main = PortalCameraController.currentView();
    if (main != null) for (PortalLink link : main.spacePath()) PortalRoutes.append(path, link);
    if (activeScene != null) for (PortalLink link : activeScene.path) PortalRoutes.append(path, link);
    return path;
  }

  public record Scene(RenderTarget target, Vector4f uvTransform) {}

  public static float unlinkedOpacity(PortalEndpoint entrance, Scene image, float openingOpacity) {
    var parent = activeScene == null ? List.<PortalLink>of() : activeScene.path;
    float viewOpacity = SURFACE_TRANSITIONS.unlinkedOpacity(parent, entrance, image != null,
        PortalixClient.portalRecursionDepth(), PortalFrameTerrainBudget.frame(), PortalixClient.portals().time());
    return Math.max(openingOpacity, viewOpacity);
  }

  public static Scene portalImage(PortalEndpoint entrance) {
    List<PortalLink> parent = activeScene == null ? List.of() : activeScene.path;
    var scene = IMAGES.get(new Surface(parent, entrance));
    if (scene == null) return null;
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    var parentViewport = activeScene == null
        ? PortalSceneViewport.full(main.width, main.height)
        : activeScene.viewport;
    return new Scene(scene.rendering.target(), scene.viewport.from(parentViewport));
  }

  static void prepareLevel() {
    var clientLevel = Minecraft.getInstance().level;
    if (level != clientLevel) {
      clear();
      level = clientLevel;
      if (level != null) {
        terrainUpdates = new ConcurrentLinkedQueue<>();
        terrainReleases = new ConcurrentLinkedQueue<>();
        for (int view = 0; view < INITIAL_VIEW_CAPACITY; view++)
          PREPARED_SCENES.addLast(new PortalRenderScene(level));
      }
    }
    SURFACE_TRANSITIONS.beginFrame(PortalFrameTerrainBudget.frame());
    RENDER_ORDER.clear();
    IMAGES.clear();
  }

  static boolean hasLevel() {
    return level != null;
  }

  static void preparePrimaryCamera(Camera camera) {
    primaryCamera = camera;
    if (level != null)
      for (var crossing : PortalCameraController.consumeCameraTransitions()) changeCameraSpace(crossing);
  }

  static void extractPrepared(DeltaTracker delta) {
    if (level == null) return;
    var client = Minecraft.getInstance();
    var root = PortalSceneFrame.primaryState();
    var camera = primaryCamera;
    var terrainWindow = limitedTerrain() ? new PortalTerrainWindow(
        SectionPos.of(terrainOrigin(root.pos)), terrainRadius()) : null;
    PortalSceneFrame.terrainWindow(camera, root, terrainWindow);
    if (PortalTerrainBackend.usesVanillaChunkEvents()) VanillaSceneTerrain.preparePrimary(client.levelRenderer, root);
    var links = PortalTopology.links(level);
    publishTerrainChanges();
    if (PortalTerrainBackend.usesVanillaChunkEvents())
      PortalSceneFrame.reclaimIndices(client.levelRenderer, SCENES.values(), IDLE_SCENES);
    var unloaded = PortalTerrainBackend.captureChanges(level.getChunkSource());
    if (!unloaded.isEmpty()) {
      PortalTerrainBackend.unloadColumns(client.levelRenderer, unloaded);
      for (var scene : SCENES.values()) scene.unloaded(unloaded);
      for (var scene : IDLE_SCENES) scene.unloaded(unloaded);
    }
    PortalEntityScenes.beginFrame(level, delta);

    if (PortalOcclusionOpenings.update(level.dimension(), links)) {
      PortalTerrainBackend.invalidateOcclusion(client.levelRenderer);
      if (PortalTerrainBackend.usesVanillaChunkEvents()) {
        for (var scene : SCENES.values()) PortalTerrainBackend.invalidateOcclusion(scene.renderer);
        for (var scene : IDLE_SCENES) PortalTerrainBackend.invalidateOcclusion(scene.renderer);
      }
    }
    plannedViews = links.isEmpty() ? List.of()
        : planScenes(root.pos, root.orientation, root.projectionMatrix, root.viewRotationMatrix, entrance -> true);
    if (plannedViews.isEmpty()) {
      PARTICLE_VIEWS.clear();
      if (!SCENES.isEmpty()) {
        IDLE_SCENES.addAll(SCENES.values());
        SCENES.clear();
      }
      for (var scene : IDLE_SCENES) scene.consumeChunkEvents();
      PortalFrameTerrainBudget.planViews(0, List.of());
      terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
      return;
    }
    Set<List<PortalLink>> used = new HashSet<>();
    for (var plan : plannedViews) used.add(plan.path());
    var iterator = SCENES.entrySet().iterator();
    while (iterator.hasNext()) {
      var entry = iterator.next();
      if (!used.contains(entry.getKey())) {
        IDLE_SCENES.add(entry.getValue());
        iterator.remove();
      }
    }

    for (var scene : SCENES.values()) scene.consumeChunkEvents();
    for (var scene : IDLE_SCENES) scene.consumeChunkEvents();
    for (var plan : plannedViews.reversed()) {
      var scene = SCENES.get(plan.path());
      if (scene == null) continue;
      scene.visible = plan.bounds();
      scene.renderedThisFrame = false;
      if (plan.bounds() == null || scene.lastRenderedFrame != PortalFrameTerrainBudget.frame() - 1)
        scene.configure(
            plan.position(), plan.orientation(), root.projectionMatrix, root.depthFar, camera, null);
      scene.extracted = plan.bounds() != null && scene.destinationReady || scene.needsTerrainPreparation();
    }
    // Reserve preparation time before the primary view consumes this frame's budget.
    var terrainPlans = new ArrayList<PortalScenePlanner.View>();
    for (var plan : plannedViews)
      if (plan.bounds() != null) terrainPlans.add(plan);
    terrainPlans.addAll(nearestHiddenViews(plannedViews, root.pos));
    var positions = new ArrayList<Vec3>();
    var renderers = new ArrayList<LevelRenderer>();
    for (var plan : terrainPlans) {
      var scene = SCENES.get(plan.path());
      if (scene == null ? PortalRenderScene.destinationLoaded(level, plan.link()) : scene.extracted) {
        positions.add(PortalViewLimits.origin(plan.link().exit().endpoint()));
        // Primary occlusion is resolved later; completed hidden views must not reserve a turn.
        if (scene != null && (scene.lastRenderedFrame == PortalFrameTerrainBudget.frame() - 1
            || scene.needsTerrainPreparation()))
          renderers.add(scene.renderer);
      }
    }
    PortalFrameTerrainBudget.planViews(positions.size(), renderers);
    if (PortalTerrainBackend.usesVanillaChunkEvents()) {
      if (positions.isEmpty()) terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
      else {
        positions.addFirst(terrainOrigin(root.pos));
        terrainWorkCameras = new TerrainWorkCameras(positions.toArray(Vec3[]::new));
      }
    }
  }

  private static void changeCameraSpace(PortalLink crossing) {
    PortalixClient.portals().cameraCrossed(crossing);
    SURFACE_TRANSITIONS.changeCameraSpace(crossing);
    var scenes = new ArrayList<>(SCENES.values());
    scenes.addAll(IDLE_SCENES);
    PortalRenderScene destination = null;
    for (var scene : scenes)
      if (scene.path.size() == 1 && PortalRoutes.sameIdentity(scene.link(), crossing)) {
        destination = scene;
        break;
      }
    if (destination != null && destination.terrainPrepared) {
      var viewport = destination.viewport;
      boolean compatibleHistory =
          destination.lastRenderedFrame == PortalFrameTerrainBudget.frame() - 1
              && viewport != null
              && viewport.isFullScreen()
              && destination.camera.fullScreenRender()
              && sameScreenProjection(destination.environmentProjection, renderProjection);
      // Backing through an unseen entrance leaves the old primary visible through
      // the exit. A camera jump (e.g. F5) can instead leave only a cropped view.
      boolean reverseHistory = destination.visible == null && IrisShaders.active()
          && fullScreenExit(crossing.exit().endpoint());
      if (reverseHistory) {
        destination.rendering.releaseShaderView();
        var primary = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
        var target = destination.rendering.target();
        if (target.width != primary.width || target.height != primary.height)
          target.resize(primary.width, primary.height);
      }
      boolean exchangedImage = destination.rendering.exchangePrimary(compatibleHistory || reverseHistory);
      int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
      PortalViewHorizon.enterView(crossing, destination.fogTransitionStart(),
          destination.targetFogRadius(limit), destination.fogTransitionTick(), !cameraFrame().isEmpty());
      destination.lastUsedFrame = PortalFrameTerrainBudget.frame();
      destination.rebase(List.of(crossing.inverse()), false);
      destination.destinationReady = false;
      if (exchangedImage) {
        var target = destination.rendering.target();
        destination.viewport = PortalSceneViewport.full(target.width, target.height);
        destination.lastRenderedFrame = PortalFrameTerrainBudget.frame() - 1;
      }
    } else {
      destination = null;
      PortalViewHorizon.clearEntered();
    }
    SCENES.clear();
    PARTICLE_VIEWS.clear();
    IDLE_SCENES.clear();
    for (var scene : scenes) {
      if (scene != destination) {
        var path = PortalRoutes.afterCrossing(scene.path, crossing);
        if (path.isEmpty() || path.size() > 1 + PortalixClient.portalRecursionDepth()) {
          scene.close();
          continue;
        }
        scene.rebase(path, scene.visible != null);
      }
      IDLE_SCENES.add(scene);
    }
  }

  private static boolean fullScreenExit(PortalEndpoint exit) {
    var camera = PortalSceneFrame.primaryState();
    var viewProjection = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
    var bounds = new PortalScreenVisibility().project(
        exit, camera.pos, viewProjection, PortalScreenVisibility.SCREEN, null);
    return PortalScreenVisibility.SCREEN.equals(bounds);
  }

  private static boolean sameScreenProjection(Matrix4fc previous, Matrix4fc current) {
    // The near plane moves during traversal. Iris keeps the previous depth
    // transform for reprojection, so only a change in screen mapping matters.
    return new Matrix4f(previous).m22(current.m22()).m32(current.m32()).equals(current, 0);
  }

  public static void renderProjection(Matrix4fc projection) {
    renderProjection.set(projection);
  }

  private static List<PortalScenePlanner.View> planScenes(
      Vec3 position, Quaternionfc orientation, Matrix4fc projection, Matrix4fc modelView,
      Predicate<PortalEndpoint> primaryVisible) {
    var sceneLevel = level;
    int recursionDepth = PortalixClient.portalRecursionDepth();
    int renderDistance = Minecraft.getInstance().options.getEffectiveRenderDistance();
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    return PortalScenePlanner.plan(VISIBILITY, sceneLevel.dimension(), position, orientation, projection, modelView,
        (eye, distance) -> PortalViewLimits.nearbyEntrances(sceneLevel, eye, distance),
        terrainRadius() * 16.0, primaryVisible, recursionDepth,
        terrainOrigin(position), terrainView(null),
        link -> PortalixClient.portalPreviewRadius(link, renderDistance),
        main.width, main.height);
  }

  public static void requestPipelineWarmup() {
    pipelinesWarmed = false;
  }

  public static void render(DeltaTracker delta, Matrix4fc modelView, boolean reservePrimaryTerrain) {
    if (!pipelinesWarmed && level != null && IrisPortalScene.renderingReady()) {
      pipelinesWarmed = true;
      PortalSurfaceRenderer.warmupPipelines();
      LinearParticleRenderer.warmupPipelines();
    }
    if (plannedViews.isEmpty()) {
      requestViews();
      if (!IDLE_SCENES.isEmpty()) trimIdleScenes(Set.copyOf(PortalTopology.links(level)));
      return;
    }
    var primaryCameraState = PortalSceneFrame.primaryState();
    Matrix4fc parentProjection = renderProjection;
    var viewEffects = new Matrix4f(modelView).rotate(primaryCameraState.orientation);
    var links = PortalTopology.links(level);
    plannedViews = planScenes(primaryCameraState.pos, primaryCameraState.orientation, parentProjection, modelView,
        entrance -> !PortalTerrainBackend.primaryOccludes(primaryCameraState, entrance));
    requestViews();
    // Iris initializes shared block materials on the primary world's first render after a pack change.
    if (!IrisPortalScene.renderingReady()) {
      PARTICLE_VIEWS.clear();
      plannedViews = List.of();
      PortalFrameTerrainBudget.planViews(0, List.of());
      terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
      return;
    }
    Set<PortalLink> liveLinks = new HashSet<>(links);
    for (var scene : SCENES.values()) {
      scene.visible = null;
      scene.drawsImage = false;
    }
    for (var plan : plannedViews.reversed()) {
      PortalRenderScene parent =
          plan.path().size() == 1 ? null : SCENES.get(plan.path().subList(0, plan.path().size() - 1));
      if (plan.path().size() > 1 && (parent == null || parent.visible == null)) continue;
      var bounds = plan.bounds();
      var scene = SCENES.get(plan.path());
      if (bounds != null) {
        // A renderer joins the active set only when it can attach its terrain graph.
        if (scene == null && !PortalRenderScene.destinationLoaded(level, plan.link())) continue;
        scene = acquireScene(plan.path(), liveLinks);
        scene.visible = bounds;
        boolean parentDrawsImage = parent == null || parent.drawsImage;
        scene.extracted = parentDrawsImage && scene.destinationReady || scene.needsTerrainPreparation();
        if (!scene.extracted) continue;
        scene.configure(plan.position(), plan.orientation(), parentProjection,
            primaryCameraState.depthFar, primaryCamera, viewEffects);
        scene.prepareTerrain(parentDrawsImage);
      }
    }
    var preparing = new HashSet<List<PortalLink>>();
    for (var plan : nearestHiddenViews(plannedViews.reversed(), primaryCameraState.pos)) {
      preparing.add(plan.path());
      var scene = acquireScene(plan.path(), liveLinks);
      scene.visible = null;
      scene.configure(plan.position(), plan.orientation(), primaryCameraState.projectionMatrix,
          primaryCameraState.depthFar, primaryCamera, null);
      scene.extracted = scene.needsTerrainPreparation();
      if (scene.extracted) scene.prepareTerrain(false);
    }
    var inactive = SCENES.entrySet().iterator();
    while (inactive.hasNext()) {
      var entry = inactive.next();
      var scene = entry.getValue();
      if (scene.visible != null) continue;
      if (preparing.contains(entry.getKey())) scene.rendering.releaseShaderView();
      else {
        scene.renderedThisFrame = false;
        IDLE_SCENES.add(scene);
        inactive.remove();
      }
    }
    RENDER_ORDER.clear();
    var particleViews = new ArrayList<PortalParticleViews.View>(SCENES.size());
    for (var plan : plannedViews) {
      var scene = SCENES.get(plan.path());
      if (scene == null) continue;
      RENDER_ORDER.add(scene);
      particleViews.add(new PortalParticleViews.View(plan.link().exit().endpoint(), plan.position()));
    }
    PARTICLE_VIEWS.publish(particleViews);
    trimIdleScenes(liveLinks);
    updateTerrainWorkCameras();
    plannedViews = List.of();
    var preparingRenderers = RENDER_ORDER.stream().filter(scene -> scene.extracted)
        .map(scene -> scene.renderer).toList();
    PortalFrameTerrainBudget.planViews(preparingRenderers.size(), preparingRenderers);
    if (reservePrimaryTerrain) PortalFrameTerrainBudget.claim(Minecraft.getInstance().levelRenderer);
    try {
      for (PortalRenderScene scene : RENDER_ORDER) {
        if (!scene.extracted) continue;
        scene.extract(delta);
        scene.lastTick = level.getGameTime();
        scene.terrainPrepared = true;
        if (!scene.drawsImage) {
          scene.maintain();
          continue;
        }
        var camera = PortalSceneFrame.sceneState(scene);
        scene.environmentProjection.set(scene.viewport.projection(camera.projectionMatrix));
        camera.projectionMatrix.set(scene.environmentProjection);
        scene.render(delta);
        if (scene.renderedThisFrame && scene.destinationReady) {
          var parent = scene.path.subList(0, scene.path.size() - 1);
          IMAGES.put(new Surface(parent, scene.link().entrance().endpoint()), scene);
        }
      }
    } finally {
      PortalTerrainBackend.restorePrimary();
    }
  }

  private static List<PortalScenePlanner.View> nearestHiddenViews(
      List<PortalScenePlanner.View> views, Vec3 cameraPosition) {
    return PortalScenePlanner.nearestHidden(views, cameraPosition, IDLE_VIEW_CAPACITY,
        link -> PortalRenderScene.destinationLoaded(level, link));
  }

  private static void updateTerrainWorkCameras() {
    if (PortalTerrainBackend.usesVanillaChunkEvents()) {
      int count = 1;
      for (var scene : RENDER_ORDER) if (scene.extracted) count++;
      if (count == 1) terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
      else {
        var positions = new Vec3[count];
        positions[0] = terrainOrigin(PortalSceneFrame.primaryState().pos);
        int index = 1;
        for (var scene : RENDER_ORDER)
          if (scene.extracted) positions[index++] = PortalViewLimits.origin(scene.link().exit().endpoint());
        terrainWorkCameras = new TerrainWorkCameras(positions);
      }
    }
  }

  public static Matrix4f surfaceProjection() {
    return new Matrix4f(activeScene == null ? renderProjection : activeScene.environmentProjection);
  }

  private static PortalRenderScene acquireScene(List<PortalLink> path, Set<PortalLink> liveLinks) {
    PortalRenderScene existing = SCENES.get(path);
    if (existing != null) {
      existing.lastUsedFrame = PortalFrameTerrainBudget.frame();
      return existing;
    }
    PortalRenderScene reusable = null;
    var exit = path.getLast().exit().endpoint();
    int bestPriority = -1;
    double nearest = Double.POSITIVE_INFINITY;
    for (PortalRenderScene candidate : IDLE_SCENES) {
      if (candidate.path.equals(path)) {
        reusable = candidate;
        break;
      }
      // A live path keeps its view caches for the next trip through the pair.
      if (liveLinks.containsAll(candidate.path)) continue;
      var oldExit = candidate.link().exit().endpoint();
      // When one end moved, leave the other end's renderer for its new route.
      int priority = 1;
      if (oldExit.equals(exit)) priority = 2;
      else if (liveLinks.stream().anyMatch(link -> link.exit().endpoint().equals(oldExit))) priority = 0;
      double distance = oldExit.center().distanceToSqr(exit.center());
      if (priority > bestPriority || priority == bestPriority && distance < nearest) {
        bestPriority = priority;
        nearest = distance;
        reusable = candidate;
      }
    }
    if (reusable == null) {
      reusable = PREPARED_SCENES.pollFirst();
      if (reusable == null) reusable = new PortalRenderScene(level);
    } else IDLE_SCENES.remove(reusable);
    reusable.bind(path);
    reusable.lastUsedFrame = PortalFrameTerrainBudget.frame();
    SCENES.put(reusable.path, reusable);
    return reusable;
  }

  private static void trimIdleScenes(Set<PortalLink> liveLinks) {
    // Replacements have claimed reusable renderers. Retire disconnected graphs
    // before they can accumulate terrain events for a route that no longer exists.
    var idle = IDLE_SCENES.iterator();
    while (idle.hasNext()) {
      var scene = idle.next();
      if (!liveLinks.containsAll(scene.path)) {
        idle.remove();
        scene.close();
      } else scene.rendering.releaseShaderView();
    }
    int available = IDLE_VIEW_CAPACITY;
    for (var scene : SCENES.values()) if (scene.visible == null) available--;
    if (IDLE_SCENES.size() <= available) return;
    IDLE_SCENES.sort(Comparator.comparingLong((PortalRenderScene scene) -> scene.lastUsedFrame).reversed());
    while (IDLE_SCENES.size() > available) IDLE_SCENES.removeLast().close();
  }

  public static void clear() {
    RenderSystem.assertOnRenderThread();
    PARTICLE_VIEWS.clear();
    level = null;
    pipelinesWarmed = false;
    sentViews = null;
    PortalTerrainBackend.invalidatePrimaryDemand();
    terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
    terrainUpdates = null;
    terrainReleases = null;
    IrisShaders.invalidatePrimaryHistory();
    if (PortalTerrainBackend.usesVanillaChunkEvents())
      ((PortalViewIndicesAccess) Minecraft.getInstance().levelRenderer).portalix$clearIndices();
    for (PortalRenderScene scene : SCENES.values()) scene.close();
    for (PortalRenderScene scene : IDLE_SCENES) scene.close();
    for (PortalRenderScene scene : PREPARED_SCENES) scene.close();
    PREPARED_SCENES.clear();
    IDLE_SCENES.clear();
    SCENES.clear();
    SURFACE_TRANSITIONS.clear();
    RENDER_ORDER.clear();
    IMAGES.clear();
    plannedViews = List.of();
    PortalOcclusionOpenings.update(null, List.of());
    PortalSceneFrame.clear();
    primaryCamera = null;
    PortalMousePicking.select(null);
    PortalEntityScenes.clear();
    PortalSurfaceRenderer.clearResources();
  }

  static final class SceneScope implements AutoCloseable {
    private final PortalRenderScene previous;
    private final MinecraftSceneRenderer.Binding binding;

    SceneScope(PortalRenderScene scene) {
      previous = activeScene;
      binding = scene.rendering.bind();
      activeScene = scene;
    }

    @Override
    public void close() {
      try {
        binding.close();
      } finally {
        activeScene = previous;
      }
    }
  }
}
