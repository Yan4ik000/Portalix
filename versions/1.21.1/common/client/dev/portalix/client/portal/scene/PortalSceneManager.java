package dev.portalix.client.portal.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.iris.IrisPortalScene;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftSceneRenderer;
import dev.portalix.client.compat.minecraft.VanillaSceneTerrain;
import dev.portalix.client.portal.PortalMousePicking;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.client.portal.terrain.PortalOcclusionOpenings;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.geometry.PortalAperture;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

@SuppressWarnings("try")
public final class PortalSceneManager {
  private static final PortalScreenVisibility VISIBILITY = new PortalScreenVisibility();
  private static final int INITIAL_VIEW_CAPACITY = 2;
  private static final int IDLE_VIEW_CAPACITY = 4;
  private static final ArrayDeque<PortalRenderScene> PREPARED_SCENES = new ArrayDeque<>();
  private static final Map<List<PortalLink>, PortalRenderScene> SCENES = new HashMap<>();
  private static final PortalParticleViews PARTICLE_VIEWS = new PortalParticleViews();
  private static final PortalSurfaceTransitions SURFACE_TRANSITIONS = new PortalSurfaceTransitions();
  private static final PortalSceneImages IMAGES = new PortalSceneImages();
  private static final List<PortalRenderScene> RENDER_ORDER = new ArrayList<>();
  private static final List<PortalRenderScene> IDLE_SCENES = new ArrayList<>();
  private static ClientLevel level;
  private static boolean pipelinesWarmed;
  private static volatile ConcurrentLinkedQueue<SectionRenderDispatcher.RenderSection> terrainUpdates;
  private static PortalRenderScene activeScene;
  private static Camera primaryCamera;
  private static final TerrainWorkCameras NO_TERRAIN_WORK_CAMERAS = new TerrainWorkCameras(new Vec3[0]);
  private static volatile TerrainWorkCameras terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
  private static final Matrix4f renderProjection = new Matrix4f();
  private static final Predicate<PortalEndpoint> VISIBLE_ENTRANCES =
      entrance -> !PortalTerrainBackend.primaryOccludes(PortalSceneFrame.primaryState(), entrance);
  private static final Predicate<PortalLink> DESTINATION_LOADED =
      link -> PortalRenderScene.destinationLoaded(level, link);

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

  public static boolean adjustingTerrainDistance() {
    return remoteView() != null || PortalViewHorizon.transitioning();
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

  public static void invalidateViewDemand() {
    PortalViewDemand.invalidate();
  }

  private static List<PortalLink> cameraFrame() {
    var view = PortalCameraController.currentView();
    return view == null ? List.of() : view.spacePath();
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
      for (var position : positions) {
        double next = position.distanceToSqr(origin.getX() + 8.0, origin.getY() + 8.0, origin.getZ() + 8.0);
        distance = Math.min(distance, next);
      }
      return distance;
    }
  }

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

  public static boolean preparingHiddenTerrain() {
    return activeScene != null && !activeScene.drawsImage;
  }

  public static RenderTarget target() {
    return activeScene == null ? null : activeScene.rendering.target();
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
    for (var scene : SCENES.values()) scene.terrainChanged(x, y, z);
    for (var scene : IDLE_SCENES) scene.terrainChanged(x, y, z);
  }

  public static void publishTerrainChanges() {
    var primary = Minecraft.getInstance().levelRenderer;
    var updates = terrainUpdates;
    var sections = VanillaSceneTerrain.sectionStorage(primary);
    SectionRenderDispatcher.RenderSection section;
    while (updates != null && (section = updates.poll()) != null) {
      long node = SectionPos.asLong(section.getOrigin());
      if (sections == null || sections.getExisting(node) != section) continue;
      int x = SectionPos.x(node), y = SectionPos.y(node), z = SectionPos.z(node);
      // The visible list contains live sections. Geometry and translucent sort state refresh
      // through those references. Only traversals that can use this mesh need new connectivity.
      VanillaSceneTerrain.compiled(primary, x, y, z);
      for (var scene : SCENES.values()) compiled(scene, x, y, z);
      for (var scene : IDLE_SCENES) compiled(scene, x, y, z);
    }
  }

  private static void compiled(PortalRenderScene scene, int x, int y, int z) {
    VanillaSceneTerrain.compiled(scene.renderer, x, y, z);
    scene.terrainChanged(x, y, z);
  }

  private static void unloaded(PortalRenderScene scene, LongSet removedChunks) {
    if (scene.renderer instanceof PortalTranslucentIndices.Access terrain) terrain.portalix$indices().unload(removedChunks);
    scene.unloaded(removedChunks);
  }

  public static Frustum entityFrustum(Frustum ordinary) {
    return activeScene == null || IrisShaders.shadowPass()
        ? ordinary
        : activeScene.camera.view.renderFrustum;
  }

  public static double particleDistance(double distance, double x, double y, double z) {
    return PARTICLE_VIEWS.distanceSquared(distance, x, y, z);
  }

  public static boolean hasParticleViews() {
    return !SCENES.isEmpty();
  }

  public static boolean cellInView(BlockPos cell) {
    return PortalRenderScene.cellInView(SCENES.values(), cell);
  }

  public static boolean hasRenderedView(PortalLink link) {
    for (var scene : SCENES.values()) {
      if (!scene.destinationReady) continue;
      if (scene.link().equals(link) || scene.link().equals(link.inverse())) return true;
    }
    return false;
  }

  public static boolean hidesCameraSource() {
    var source = new ArrayList<PortalLink>();
    if (activeScene != null && activeScene.camera.getEntity() != null)
      for (var change : PortalEntityScenes.frame(activeScene.camera.getEntity()))
        PortalRoutes.append(source, change);
    return (activeScene == null
            || activeScene.camera.getEntity() != null && cameraPath().equals(source))
        && Minecraft.getInstance().options.getCameraType().isFirstPerson();
  }

  public static List<PortalLink> cameraPath() {
    List<PortalLink> path = new ArrayList<>();
    var main = PortalCameraController.currentView();
    if (main != null) for (PortalLink link : main.spacePath()) PortalRoutes.append(path, link);
    if (activeScene != null) for (PortalLink link : activeScene.path) PortalRoutes.append(path, link);
    return path;
  }

  public record Scene(
      RenderTarget target, Vector4f uvTransform, RenderTarget previous, float phase, Matrix4fc reprojection) {}

  public static float unlinkedOpacity(PortalEndpoint entrance, Scene image, float openingOpacity) {
    var parent = activeScene == null ? List.<PortalLink>of() : activeScene.path;
    float viewOpacity = SURFACE_TRANSITIONS.unlinkedOpacity(parent, entrance, image != null,
        PortalixClient.portalRecursionDepth(), PortalFrameTerrainBudget.frame(), PortalixClient.portals().time(),
        PortalSceneFrame.primaryState().pos);
    return Math.max(openingOpacity, viewOpacity);
  }

  public static Scene portalImage(PortalEndpoint entrance) {
    return IMAGES.image(activeScene, entrance);
  }

  static void prepareLevel() {
    var clientLevel = Minecraft.getInstance().level;
    if (level != clientLevel) {
      clear();
      level = clientLevel;
      if (level != null) {
        terrainUpdates = new ConcurrentLinkedQueue<>();
        for (int view = 0; view < INITIAL_VIEW_CAPACITY; view++)
          PREPARED_SCENES.addLast(new PortalRenderScene(level));
        // PostChain retains the current main target, so the first view must own it during setup.
        var first = PREPARED_SCENES.getFirst();
        try (var ignored = new SceneScope(first)) {
          first.rendering.prepareTarget();
        }
      }
    }
    // The main window may have shrunk since these targets were prepared.
    PREPARED_SCENES.removeIf(PortalSceneManager::discardOversized);
    VISIBILITY.useBundledAperture(ModResourceReload.bundledPortalShaders());
    PortalOcclusionHistory.beginFrame(PortalFrameTerrainBudget.frame());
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

  static void render(DeltaTracker delta) {
    if (!pipelinesWarmed && level != null && IrisPortalScene.renderingReady()) {
      pipelinesWarmed = true;
      PortalSurfaceRenderer.warmupPipelines();
    }
    var client = Minecraft.getInstance();
    var root = PortalSceneFrame.primaryState();
    renderProjection.set(root.projectionMatrix);
    var terrainWindow = limitedTerrain() ? new PortalTerrainWindow(
        SectionPos.of(terrainOrigin(root.pos)), terrainRadius()) : null;
    PortalSceneFrame.terrainWindow(root, terrainWindow);
    if (PortalTerrainBackend.usesVanillaChunkEvents()) VanillaSceneTerrain.preparePrimary(client.levelRenderer, root);
    var links = PortalTopology.links(level);
    publishTerrainChanges();
    var unloaded = PortalTerrainBackend.captureChanges(level.getChunkSource());
    if (!unloaded.isEmpty()) {
      PortalTerrainBackend.unloadColumns(client.levelRenderer, unloaded);
      for (var scene : SCENES.values()) unloaded(scene, unloaded);
      for (var scene : IDLE_SCENES) unloaded(scene, unloaded);
    }
    PortalEntityScenes.beginFrame(level, delta);

    if (PortalOcclusionOpenings.update(level.dimension(), links)) {
      PortalTerrainBackend.invalidateOcclusion(client.levelRenderer);
      if (PortalTerrainBackend.usesVanillaChunkEvents()) {
        for (var scene : SCENES.values()) PortalTerrainBackend.invalidateOcclusion(scene.renderer);
        for (var scene : IDLE_SCENES) PortalTerrainBackend.invalidateOcclusion(scene.renderer);
      }
    }
    // In 1.21.1 the final matrices and primary visibility are available together, before
    // either renderer consumes terrain work. Use one plan for demand, preparation and drawing.
    List<PortalScenePlanner.View> plannedViews = links.isEmpty() ? List.of() : planScenes(root);
    PortalViewDemand.request(plannedViews, cameraFrame());
    if (plannedViews.isEmpty()) {
      if (GuiAccess.screen(client) instanceof ReceivingLevelScreen
          && links.isEmpty() && pipelinesWarmed)
        PortalSceneWarmup.render(level, primaryCamera, delta, true, PREPARED_SCENES);
      PARTICLE_VIEWS.clear();
      if (!SCENES.isEmpty()) {
        IDLE_SCENES.addAll(SCENES.values());
        SCENES.clear();
      }
      for (var scene : IDLE_SCENES) scene.consumeChunkEvents();
      if (!IDLE_SCENES.isEmpty()) trimIdleScenes(Set.copyOf(links));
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
    renderViews(delta, root, plannedViews, links);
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
              && destination.camera.view.fullScreenRender()
              && sameScreenProjection(destination.environmentProjection, renderProjection);
      boolean exchangedImage = destination.rendering.exchangePrimary(compatibleHistory, destination.visible == null);
      int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
      PortalViewHorizon.enterView(crossing, destination.fogTransitionStart(),
          destination.targetFogRadius(limit), destination.fogTransitionTick(), !cameraFrame().isEmpty());
      destination.lastUsedFrame = PortalFrameTerrainBudget.frame();
      destination.rebase(List.of(crossing.inverse()), false);
      destination.destinationReady = false;
      if (exchangedImage) {
        var target = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
        destination.viewport = PortalSceneViewport.full(target.width, target.height);
        destination.lastRenderedFrame = PortalFrameTerrainBudget.frame() - 1;
      }
    } else {
      destination = null;
      PortalViewHorizon.clearEntered();
      IrisShaders.invalidatePrimaryHistory();
      PortalTerrainBackend.exchangePrimary(null);
    }
    SCENES.clear();
    PARTICLE_VIEWS.clear();
    IDLE_SCENES.clear();
    for (var scene : scenes) {
      if (scene != destination) {
        var path = PortalRoutes.afterCrossing(scene.path, crossing);
        if (path.isEmpty() || path.size() > 1 + PortalixClient.portalRecursionDepth()) {
          retire(scene);
          continue;
        }
        scene.rebase(path, scene.visible != null);
      }
      IDLE_SCENES.add(scene);
    }
  }

  private static boolean sameScreenProjection(Matrix4fc previous, Matrix4fc current) {
    // Iris reprojects depth with the previous near and far planes.
    return new Matrix4f(previous).m22(current.m22()).m32(current.m32()).equals(current, 0);
  }

  private static List<PortalScenePlanner.View> planScenes(PortalCameraRenderState root) {
    var sceneLevel = level;
    int recursionDepth = PortalixClient.portalRecursionDepth();
    int renderDistance = Minecraft.getInstance().options.getEffectiveRenderDistance();
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    return PortalScenePlanner.plan(VISIBILITY, sceneLevel.dimension(), root.pos, root.orientation, root.projectionMatrix,
        root.viewRotationMatrix, (eye, distance) -> PortalViewLimits.nearbyEntrances(sceneLevel, eye, distance),
        terrainRadius() * 16.0, VISIBLE_ENTRANCES,
        recursionDepth, terrainOrigin(root.pos), terrainView(null),
        link -> PortalixClient.portalPreviewRadius(link, renderDistance),
        main.width, main.height);
  }

  private static void renderViews(DeltaTracker delta, PortalCameraRenderState root,
      List<PortalScenePlanner.View> plannedViews, List<PortalLink> links) {
    // Iris initializes shared block materials on the primary world's first render after a pack change.
    if (!IrisPortalScene.renderingReady()) {
      PARTICLE_VIEWS.clear();
      PortalFrameTerrainBudget.planViews(0, List.of());
      terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
      return;
    }
    var viewEffects = new Matrix4f(root.viewRotationMatrix).rotate(root.orientation);
    boolean testWalls = PortalOccluder.projectsFromEye(root.projectionMatrix, viewEffects);
    Set<PortalLink> liveLinks = new HashSet<>(links);
    for (var scene : SCENES.values()) {
      scene.visible = null;
      scene.renderedThisFrame = false;
      scene.drawsImage = false;
    }
    for (int i = plannedViews.size() - 1; i >= 0; i--) {
      var plan = plannedViews.get(i);
      PortalRenderScene parent =
          plan.path().size() == 1 ? null : SCENES.get(plan.path().subList(0, plan.path().size() - 1));
      if (plan.path().size() > 1 && (parent == null || parent.visible == null)) continue;
      var bounds = plan.bounds();
      var scene = SCENES.get(plan.path());
      if (bounds != null) {
        // Keep the route requested so a newly exposed surface can draw immediately.
        if (testWalls && PortalOcclusionHistory.hidden(level, parent, plan.link().entrance().endpoint())) continue;
        // A renderer joins the active set only when it can attach its terrain graph.
        if (scene == null && !PortalRenderScene.destinationLoaded(level, plan.link())) continue;
        scene = acquireScene(plan.path(), liveLinks);
        scene.visible = bounds;
        boolean parentDrawsImage = parent == null || parent.drawsImage;
        scene.configure(plan.position(), plan.orientation(), root.projectionMatrix, root.viewRotationMatrix,
            root.depthFar, primaryCamera, viewEffects);
        scene.extracted = parentDrawsImage && scene.destinationReady || scene.needsTerrainPreparation();
        if (scene.extracted) scene.prepareTerrain(parentDrawsImage);
      }
    }
    var preparing = new HashSet<List<PortalLink>>();
    for (var plan : nearestHiddenViews(plannedViews.reversed(), root.pos)) {
      preparing.add(plan.path());
      var scene = acquireScene(plan.path(), liveLinks);
      scene.visible = null;
      scene.configure(plan.position(), plan.orientation(), root.projectionMatrix, root.viewRotationMatrix,
          root.depthFar, primaryCamera, null);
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
    var preparingRenderers = new ArrayList<LevelRenderer>(SCENES.size());
    var particleViews = new ArrayList<PortalParticleViews.View>(SCENES.size());
    for (var plan : plannedViews) {
      var scene = SCENES.get(plan.path());
      if (scene == null) continue;
      IMAGES.prepare(scene);
      if (scene.extracted) {
        RENDER_ORDER.add(scene);
        preparingRenderers.add(scene.renderer);
      }
      particleViews.add(new PortalParticleViews.View(plan.link().exit().endpoint(), plan.position()));
    }
    PARTICLE_VIEWS.publish(particleViews);
    trimIdleScenes(liveLinks);
    updateTerrainWorkCameras();
    PortalFrameTerrainBudget.planViews(preparingRenderers.size(), preparingRenderers);
    PortalFrameTerrainBudget.claim(Minecraft.getInstance().levelRenderer);
    try {
      for (PortalRenderScene scene : RENDER_ORDER) {
        scene.extract(delta);
        scene.lastTick = level.getGameTime();
        scene.terrainPrepared = true;
        if (!scene.drawsImage) {
          scene.maintain();
          continue;
        }
        draw(scene, delta);
      }
    } finally {
      PortalTerrainBackend.restorePrimary();
    }
  }

  static void resetWaterFog(PortalSceneCamera camera) {
    camera.waterFog = PortalSceneCamera.NO_WATER_FOG;
  }

  static boolean requiresFullArrival(PortalEndpoint entrance, Vec3 eye, double approachSpeed) {
    // When strafing through the opening, only half the screen sees the exit.
    // Iris can promote its history only if the image and frustum cover the whole frame.
    return IrisShaders.active() && PortalAperture.containsPassage(entrance, eye)
        && Math.abs(PortalAperture.signedDistance(entrance, eye)) <= entrance.width() / 2 + approachSpeed;
  }

  static void extractInitialState(PortalRenderScene scene, Camera root) {
    scene.camera.extractRenderState(root.getPartialTickTime());
  }

  static void releaseRenderer(PortalRenderScene scene) {
    scene.rendering.release();
  }

  static void draw(PortalRenderScene scene, DeltaTracker delta) {
    var camera = PortalSceneFrame.sceneState(scene);
    scene.environmentProjection.set(scene.viewport.projection(camera.projectionMatrix));
    scene.samples.prepare(scene, camera.pos, camera.viewRotationMatrix,
        scene.lastRenderedFrame == PortalFrameTerrainBudget.frame() - 1);
    camera.projectionMatrix.set(scene.environmentProjection);
    scene.render(delta);
  }

  private static List<PortalScenePlanner.View> nearestHiddenViews(
      List<PortalScenePlanner.View> views, Vec3 cameraPosition) {
    return PortalScenePlanner.nearestHidden(views, cameraPosition, IDLE_VIEW_CAPACITY, DESTINATION_LOADED);
  }

  private static void updateTerrainWorkCameras() {
    if (PortalTerrainBackend.usesVanillaChunkEvents()) {
      if (RENDER_ORDER.isEmpty()) terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
      else {
        var positions = new Vec3[RENDER_ORDER.size() + 1];
        positions[0] = terrainOrigin(PortalSceneFrame.primaryState().pos);
        int index = 1;
        for (var scene : RENDER_ORDER)
          positions[index++] = PortalViewLimits.origin(scene.link().exit().endpoint());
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
    reusable.drawsImage = false;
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
        retire(scene);
      } else {
        scene.samples.close();
        scene.rendering.releaseShaderView();
      }
    }
    int available = IDLE_VIEW_CAPACITY;
    for (var scene : SCENES.values()) if (scene.visible == null) available--;
    if (IDLE_SCENES.size() <= available) return;
    IDLE_SCENES.sort(Comparator.comparingLong((PortalRenderScene scene) -> scene.lastUsedFrame).reversed());
    while (IDLE_SCENES.size() > available) retire(IDLE_SCENES.removeLast());
  }

  private static void retire(PortalRenderScene scene) {
    if (PREPARED_SCENES.size() >= INITIAL_VIEW_CAPACITY) {
      scene.close();
      return;
    }
    if (discardOversized(scene)) return;
    scene.release();
    PREPARED_SCENES.addFirst(scene);
  }

  private static boolean discardOversized(PortalRenderScene scene) {
    // A renderer keeps several full-size post-process attachments. Bound the
    // combined area of the two spare views to one window, even after a crossing.
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    var target = scene.rendering.target();
    if ((long) target.width * target.height * INITIAL_VIEW_CAPACITY <= (long) main.width * main.height)
      return false;
    scene.close();
    return true;
  }

  public static void releaseLevel(ClientLevel previous) {
    // The loading screen can render the new level before the first client tick replaces the session.
    if (level == previous) clear();
  }

  public static void clear() {
    RenderSystem.assertOnRenderThread();
    PARTICLE_VIEWS.clear();
    level = null;
    pipelinesWarmed = false;
    PortalSceneWarmup.reset();
    PortalViewDemand.invalidate();
    PortalTerrainBackend.invalidatePrimaryDemand();
    terrainWorkCameras = NO_TERRAIN_WORK_CAMERAS;
    terrainUpdates = null;
    IrisShaders.invalidatePrimaryHistory();
    for (PortalRenderScene scene : SCENES.values()) scene.close();
    for (PortalRenderScene scene : IDLE_SCENES) scene.close();
    for (PortalRenderScene scene : PREPARED_SCENES) scene.close();
    PREPARED_SCENES.clear();
    IDLE_SCENES.clear();
    SCENES.clear();
    PortalOcclusionHistory.clear();
    SURFACE_TRANSITIONS.clear();
    RENDER_ORDER.clear();
    IMAGES.clear();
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
