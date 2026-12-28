package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.mixin.compat.sodium.LevelRendererAccessor;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class SodiumTerrainIntegration implements SodiumTerrainMeshes {
  private static final Map<LevelRenderer, View> views = new IdentityHashMap<>();
  private static View collecting;
  private static LevelRenderer prepared;
  private static SodiumVisibility recording;
  private static boolean cached;
  private static int traversalFrame;

  static {
    // The spawn view may have no translucent sections when it is first rendered.
    SodiumVisibility.class.getNestMembers();
    SodiumPortalIndices.class.getNestMembers();
    if (!SodiumRenderVersions.SECTION_COLLECTORS) SodiumLegacyIndices.class.getNestMembers();
  }

  private static final class View {
    final SodiumVisibility traversal = new SodiumVisibility();
    final LongOpenHashSet visible = new LongOpenHashSet();
    final Matrix4f matrix = new Matrix4f();
    PortalTerrainWindow window;
    PortalCullPlane exit;
    Vec3 eye;
    boolean ready;
    boolean replaying;
    boolean resetVisible;

    void resetVisibility() {
      if (!resetVisible) return;
      traversal.invalidate();
      visible.clear();
      resetVisible = false;
    }

    boolean matches(PortalCameraRenderState camera) {
      return readyAt(camera) && matrix.equals(((PortalFrustumState) camera.cullFrustum).portalix$cullingMatrix());
    }

    boolean readyAt(PortalCameraRenderState camera) {
      if (!ready || visible.isEmpty() || !camera.pos.equals(eye) || camera.cullFrustum == null) return false;
      var frustum = (PortalFrustumState) camera.cullFrustum;
      return Objects.equals(window, frustum.portalix$terrainWindow())
          && Objects.equals(exit, frustum.portalix$exitPlane());
    }
  }

  public static void clear() {
    SodiumPortalIndices.clear();
    traversalFrame = 0;
    views.clear();
    cached = false;
    prepared = null;
  }

  public static void prepare(Camera camera, Runnable setup) {
    var renderer = Minecraft.getInstance().levelRenderer;
    var view = views.computeIfAbsent(renderer, ignored -> new View());
    var previous = collecting;
    collecting = view;
    try {
      var state = PortalSceneFrame.currentCameraState();
      var frustum = state == null ? null : (PortalFrustumState) state.cullFrustum;
      var window = frustum == null ? null : frustum.portalix$terrainWindow();
      // One renderer serves many apertures. The camera may stay still while its terrain range changes.
      if (PortalSceneManager.isPortalView() || renderer != prepared || view.eye == null
          || !Objects.equals(window, view.window))
        SodiumWorldRenderer.instance().scheduleTerrainUpdate();
      setup.run();
      view.window = window;
      if (frustum != null) {
        view.eye = camera.getPosition();
        view.exit = frustum.portalix$exitPlane();
        view.matrix.set(frustum.portalix$cullingMatrix());
      } else view.ready = false;
      prepared = renderer;
      if (PortalSceneManager.isPortalView()) PortalFrameTerrainBudget.claim(renderer).finish();
    } finally {
      recording = null;
      collecting = previous;
    }
  }

  public static void beginTraversal() {
    if (collecting == null) return;
    collecting.resetVisible = true;
    collecting.ready = true;
    PortalTerrainBackend.invalidatePrimaryDemand();
  }

  public static void endTraversal() {
    // An empty out-of-graph tree has no collector callbacks.
    if (collecting != null) collecting.resetVisibility();
  }

  public static boolean replay(SodiumVisibility.Collector collector, Viewport viewport,
      float distance, boolean occlusion, int frame) {
    // Sodium 0.6 uses this same sequence for task submitTime, even on an uncached traversal.
    traversalFrame = frame;
    if (collecting == null || views.size() < 2) return false;
    var state = PortalSceneFrame.currentCameraState();
    if (state == null || state.cullFrustum == null) return false;
    var frustum = (PortalFrustumState) state.cullFrustum;
    var traversal = collecting.traversal;
    if (traversal.matches(frustum, state.pos, viewport, distance, occlusion)) {
      collecting.resetVisible = false;
      collecting.replaying = true;
      try {
        traversal.replay(collector, frame, SodiumPortalFrustum.drawViewport(viewport).getChunkCoord());
      } finally {
        collecting.replaying = false;
      }
      return true;
    }
    collecting.resetVisibility();
    traversal.begin(frustum, state.pos, viewport, distance, occlusion);
    recording = traversal;
    return false;
  }

  public static void stamp(RenderSection section) {
    if (recording != null) recording.stamp(section);
  }

  public static void finishTraversal() {
    if (recording == null) return;
    recording.finish();
    recording = null;
    cached = true;
  }

  public static void graphChanged(int x, int z) {
    if (!cached) return;
    cached = false;
    for (var view : views.values()) {
      view.traversal.invalidateColumn(x, z);
      cached |= view.traversal.cached();
    }
  }

  public static void visit(RenderSection section) {
    if (collecting == null) return;
    SodiumPortalIndices.visit(section);
    if (!collecting.replaying) {
      collecting.resetVisibility();
      if (recording != null) recording.accept(section);
      collecting.visible.add(SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ()));
    }
    if (!section.isBuilt() || section.getLastSubmittedFrame() > section.getLastUploadFrame())
      collecting.ready = false;
  }

  public static void pendingUpdate() {
    if (collecting != null) collecting.ready = false;
  }

  static boolean visible(RenderSection section) {
    // Sodium stamps the BFS queue before frustum rejection. The collector contains
    // only accepted sections, including those from the out-of-graph tree traversal.
    var view = views.get(Minecraft.getInstance().levelRenderer);
    return view == null || view.visible.contains(SectionPos.asLong(
        section.getChunkX(), section.getChunkY(), section.getChunkZ()));
  }

  @Override
  public void restorePrimary() {
    if (prepared != Minecraft.getInstance().levelRenderer) SodiumWorldRenderer.instance().scheduleTerrainUpdate();
  }

  @Override
  public void exchangePrimary(@Nullable LevelRenderer renderer) {
    // Even an unseen exit changes which eye owns the native translucent ranges.
    SodiumPortalIndices.exchangePrimary(traversalFrame);
    var primary = Minecraft.getInstance().levelRenderer;
    var previous = views.remove(primary);
    if (renderer != null) {
      var incoming = views.remove(renderer);
      if (previous != null) views.put(renderer, previous);
      if (incoming != null) views.put(primary, incoming);
    }
    SodiumWorldRenderer.instance().scheduleTerrainUpdate();
  }

  @Override
  public boolean meshesReady(LevelRenderer renderer, PortalCameraRenderState camera) {
    var view = views.get(renderer);
    return view != null && view.matches(camera) && !PortalSceneManager.hasPendingTerrainChanges();
  }

  @Override
  public boolean primaryOccluderReady(PortalCameraRenderState camera, BlockPos wall) {
    var view = views.get(Minecraft.getInstance().levelRenderer);
    // Camera roll can keep settling between frames. For a known wall we can test the
    // current frustum directly, without reusing the previous frustum's negative results.
    return view != null && view.readyAt(camera) && view.visible.contains(SectionPos.asLong(wall))
        && camera.cullFrustum.isVisible(new AABB(wall)) && !PortalSceneManager.hasPendingTerrainChanges();
  }

  @Override
  public boolean primaryOccludes(PortalCameraRenderState camera, AABB bounds) {
    var view = views.get(Minecraft.getInstance().levelRenderer);
    if (view == null || !view.matches(camera) || !camera.cullFrustum.isVisible(bounds)) return false;
    var world = SodiumWorldRenderer.instance();
    int x0 = SectionPos.posToSectionCoord(bounds.minX), x1 = SectionPos.posToSectionCoord(bounds.maxX);
    int y0 = SectionPos.posToSectionCoord(bounds.minY), y1 = SectionPos.posToSectionCoord(bounds.maxY);
    int z0 = SectionPos.posToSectionCoord(bounds.minZ), z1 = SectionPos.posToSectionCoord(bounds.maxZ);
    for (int x = x0; x <= x1; x++)
      for (int y = y0; y <= y1; y++)
        for (int z = z0; z <= z1; z++)
          if (view.visible.contains(SectionPos.asLong(x, y, z)) || !world.isSectionReady(x, y, z))
            return false;
    return true;
  }

  @Override
  public void release(LevelRenderer renderer) {
    SodiumPortalIndices.release(renderer);
    views.remove(renderer);
    if (prepared == renderer) prepared = null;
    ((LevelRendererAccessor) renderer).portalix$renderer(null);
  }

  @Override
  public void retarget(LevelRenderer renderer) {
    SodiumPortalIndices.release(renderer);
    views.remove(renderer);
  }

  @Override
  public void invalidateOcclusion(LevelRenderer renderer) {
    views.remove(renderer);
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) world.scheduleTerrainUpdate();
  }
}
