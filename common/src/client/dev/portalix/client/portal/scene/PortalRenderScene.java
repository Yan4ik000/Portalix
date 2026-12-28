package dev.portalix.client.portal.scene;

import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.minecraft.MinecraftSceneRenderer;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.client.portal.terrain.PortalTerrainDemand;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.LevelHeights;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalViewLimits;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;

@SuppressWarnings("try")
final class PortalRenderScene implements AutoCloseable {
  private final ClientLevel level;
  final MinecraftSceneRenderer rendering;
  final LevelRenderer renderer;
  final PortalSceneCamera camera = new PortalSceneCamera();
  final PortalSceneSamples samples = new PortalSceneSamples();
  final Matrix4f environmentProjection = new Matrix4f();
  List<PortalLink> path;
  boolean renderedThisFrame;
  boolean destinationReady;
  boolean terrainComplete;
  boolean terrainPrepared;
  boolean extracted;
  boolean drawsImage;
  double approachSpeed;
  long lastTick = Long.MIN_VALUE;
  long lastRenderedFrame = Long.MIN_VALUE;
  long lastUsedFrame = Long.MIN_VALUE;
  private int waitingForColumnsAtRadius = -1;
  private long completenessTick = Long.MIN_VALUE;
  private double fogTransitionStart;
  private double fogTransitionTick = Double.NEGATIVE_INFINITY;
  PortalScreenVisibility.Bounds visible;
  PortalSceneViewport viewport;

  PortalRenderScene(ClientLevel level) {
    this.level = level;
    rendering = new MinecraftSceneRenderer(level);
    renderer = rendering.renderer();
  }

  static boolean cellInView(Iterable<PortalRenderScene> scenes, BlockPos cell) {
    var bounds = new AABB(cell);
    var primary = PortalSceneFrame.primaryState();
    if (primary == null || primary.cullFrustum == null || primary.cullFrustum.isVisible(bounds)) return true;
    for (var scene : scenes) {
      if (!scene.drawsImage) continue;
      var frustum = scene.camera.view.renderFrustum;
      if (frustum != null && frustum.isVisible(bounds)) return true;
    }
    return false;
  }

  void bind(List<PortalLink> path) {
    var bound = List.copyOf(path);
    if (bound.equals(this.path)) return;
    boolean retarget =
        this.path != null && !link().exit().endpoint().equals(bound.getLast().exit().endpoint());
    if (this.path == null || retarget) PortalSceneManager.resetWaterFog(camera);
    samples.close();
    this.path = bound;
    renderedThisFrame = false;
    lastRenderedFrame = Long.MIN_VALUE;
    terrainPrepared = false;
    destinationReady = false;
    terrainComplete = false;
    if (retarget) rendering.retarget();
    else rendering.invalidateHistory();
    lastTick = Long.MIN_VALUE;
    waitingForColumnsAtRadius = -1;
    completenessTick = Long.MIN_VALUE;
    fogTransitionTick = Double.NEGATIVE_INFINITY;
  }

  void rebase(List<PortalLink> path, boolean preserveFog) {
    int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
    double previous = preserveFog ? fogRadius(limit) : 0;
    samples.close();
    this.path = List.copyOf(path);
    if (preserveFog) {
      double target = targetFogRadius(limit);
      if (Math.abs(previous - target) > 1.0e-4) {
        fogTransitionStart = previous;
        fogTransitionTick = PortalViewHorizon.frameTick();
      } else fogTransitionTick = Double.NEGATIVE_INFINITY;
    } else fogTransitionTick = Double.NEGATIVE_INFINITY;
    renderedThisFrame = false;
    lastTick = Long.MIN_VALUE;
    waitingForColumnsAtRadius = -1;
    completenessTick = Long.MIN_VALUE;
  }

  PortalLink link() {
    return path.getLast();
  }

  boolean needsTerrainPreparation() {
    if ((visible == null || !destinationReady) && !destinationLoaded(level, link())) return false;
    if (visible != null && !destinationReady) return true;
    int radius = terrainRadius();
    return PortalTerrainBackend.hasChunkChanges(PortalViewLimits.origin(link().exit().endpoint()), radius)
        || lastTick != level.getGameTime()
            && (camera.view.frustumChanged(MinecraftCamera.position(camera)) || !terrainComplete && waitingForColumnsAtRadius != radius);
  }

  static boolean destinationLoaded(ClientLevel level, PortalLink link) {
    var center = PortalViewLimits.frontColumn(link.exit().endpoint());
    return level.getChunkSource().getChunk(ChunkPositions.x(center), ChunkPositions.z(center), ChunkStatus.FULL, false) != null;
  }

  double fogTransitionStart() {
    return fogTransitionStart;
  }

  double fogTransitionTick() {
    return fogTransitionTick;
  }

  double targetFogRadius(int limit) {
    return PortalSceneManager.targetFogRadius(this, limit);
  }

  double fogRadius(int limit) {
    double target = targetFogRadius(limit);
    if (fogTransitionTick == Double.NEGATIVE_INFINITY) return target;
    double value = PortalViewHorizon.transitionRadius(fogTransitionStart, target, fogTransitionTick);
    if (PortalViewHorizon.transitionComplete(fogTransitionTick))
      fogTransitionTick = Double.NEGATIVE_INFINITY;
    return value;
  }

  int terrainRadius() {
    int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
    return (int) Math.ceil(fogRadius(limit));
  }

  void consumeChunkEvents() {
    if (PortalTerrainBackend.publishChunkChanges(
        renderer, PortalViewLimits.origin(link().exit().endpoint()), terrainRadius())) {
      terrainComplete = false;
      waitingForColumnsAtRadius = -1;
      completenessTick = Long.MIN_VALUE;
    }
  }

  void terrainChanged(int x, int y, int z) {
    if (!terrainComplete) return;
    var window = ((PortalFrustumState) camera.getCullFrustum()).portalix$terrainWindow();
    var center = window.center();
    int radius = window.radius() + 1;
    // Include boundary neighbours: mesh changes can open an occlusion path into the view.
    if (Math.abs(x - center.x()) <= radius && Math.abs(y - center.y()) <= radius
        && Math.abs(z - center.z()) <= radius) terrainComplete = false;
  }

  void configure(
      Vec3 position, Quaternionf orientation, Matrix4fc baseProjection, Matrix4fc primaryView,
      float far, Camera root, Matrix4fc viewEffects) {
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    var entrance = link().entrance().endpoint();
    var entity = MinecraftCamera.entity(root);
    Vec3 velocity = entity == null ? Vec3.ZERO
        : entity.position().subtract(entity.xo, entity.yo, entity.zo);
    var view = PortalCameraController.currentView();
    if (view != null)
      for (var crossing : view.spacePath()) velocity = crossing.transform().vector(velocity);
    approachSpeed = PortalViewLimits.approachSpeed(entrance, velocity);
    Vec3 eye = path.size() == 1 && (visible != null || approachSpeed > 0)
        ? link().inverse().transform().point(position) : null;
    boolean arrival = eye != null && PortalViewLimits.inArrivalRange(entrance, eye, approachSpeed);
    var bounds = visible == null ? null : PortalSceneViewport.of(visible, main.width, main.height, path.size() - 1);
    if (bounds != null) {
      if (arrival && PortalSceneManager.requiresFullArrival(entrance, eye, approachSpeed))
        bounds = PortalSceneViewport.full(main.width, main.height);
      var target = rendering.target();
      viewport = bounds.retainSize(samples.retainedWidth(target.width), target.height);
      // On approach the retained full-size image can become the next primary
      // view. Cull against that image, even while the rim covers some pixels.
      if (arrival && viewport.isFullScreen()) bounds = viewport;
      if (arrival) {
        bounds = PortalSceneImages.raster(this, bounds, baseProjection, primaryView);
        if (bounds == null) viewport = null;
      }
    }
    camera.configure(
        level,
        root,
        position,
        orientation,
        baseProjection,
        far,
        bounds,
        link().exit().endpoint(),
        arrival,
        terrainRadius(),
        viewEffects);
    PortalSceneManager.extractInitialState(this, root);
    renderedThisFrame = false;
  }

  void prepareTerrain(boolean parentDrawsImage) {
    try (var ignored = new PortalSceneManager.SceneScope(this)) {
      rendering.attachTerrain();
      if (visible != null) updateDestinationReadiness();
    }
    drawsImage = visible != null && destinationReady && parentDrawsImage;
  }

  void extract(DeltaTracker delta) {
    try (var ignored = new PortalSceneManager.SceneScope(this)) {
      rendering.extract(delta, camera, drawsImage);
    }
  }

  void maintain() {
    try (var ignored = new PortalSceneManager.SceneScope(this)) {
      rendering.maintain();
      updateCompleteness();
    }
  }

  void render(DeltaTracker delta) {
    try (var ignored = new PortalSceneManager.SceneScope(this)) {
      if (lastRenderedFrame != PortalFrameTerrainBudget.frame() - 1) rendering.invalidateHistory();
      rendering.render(delta, camera, link().exit().endpoint(), samples.width(), viewport.targetHeight());
      renderedThisFrame = true;
      lastRenderedFrame = PortalFrameTerrainBudget.frame();
      updateCompleteness();
    }
  }

  void unloaded(LongSet removedChunks) {
    var portal = link().exit().endpoint();
    var position = BlockPos.containing(PortalViewLimits.origin(portal));
    if (removedChunks.contains(ChunkPositions.pack(position.getX() >> 4, position.getZ() >> 4)))
      destinationReady = false;
  }

  private void updateCompleteness() {
    if (visible != null) {
      terrainComplete = false;
      waitingForColumnsAtRadius = -1;
    } else if (completenessTick != level.getGameTime()) {
      var state = PortalSceneFrame.sceneState(this);
      waitingForColumnsAtRadius = PortalTerrainDemand.resident(state.pos, state.cullFrustum) ? -1 : terrainRadius();
      terrainComplete = waitingForColumnsAtRadius < 0 && PortalTerrainBackend.meshesReady(renderer, state);
      completenessTick = level.getGameTime();
    }
    updateDestinationReadiness();
  }

  private void updateDestinationReadiness() {
    if (destinationReady) return;
    Vec3 exit = PortalViewLimits.origin(link().exit().endpoint());
    var block = BlockPos.containing(exit);
    var chunk =
        level
            .getChunkSource()
            .getChunk(block.getX() >> 4, block.getZ() >> 4, ChunkStatus.FULL, false);
    boolean empty =
        chunk != null
            && block.getY() >= LevelHeights.minY(level) && block.getY() <= LevelHeights.maxY(level)
            && chunk.getSection(chunk.getSectionIndex(block.getY())).hasOnlyAir();
    destinationReady = empty || chunk != null && rendering.isSectionVisible(block);
  }

  void release() {
    try (var ignored = new PortalSceneManager.SceneScope(this)) {
      samples.close();
      PortalSceneManager.releaseRenderer(this);
    }
    path = null;
    visible = null;
    viewport = null;
  }

  @Override
  public void close() {
    try (var ignored = new PortalSceneManager.SceneScope(this)) {
      samples.close();
      rendering.close();
    }
  }
}
