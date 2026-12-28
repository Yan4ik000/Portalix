package dev.portalix.client.compat.sodium.v08;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.compat.java.ScopedValue;
import it.unimi.dsi.fastutil.objects.Reference2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class SodiumSceneView {
  public static final ScopedValue<SodiumSceneView> ACTIVE = ScopedValue.newInstance();
  private static SodiumSceneView culling;
  private static long nextTraversal;

  private final Reference2IntLinkedOpenHashMap<RenderSection> visible = new Reference2IntLinkedOpenHashMap<>();
  private final ReferenceOpenHashSet<RenderSection> traversed = new ReferenceOpenHashSet<>();
  private CullingFootprint footprint;
  private Vec3 position;
  private Vec3 cullOrigin;
  private float distance;
  private boolean spectator;
  private boolean occlusionCulling;
  private long revision = -1;
  private int frame;
  private long traversal;
  private SectionPos eyeSection;
  private boolean needsRevisitForPendingUpdates;

  public final LevelRenderer renderer;
  public long usedFrame;
  public SectionCollector collector;
  public SortedRenderLists lists = SortedRenderLists.empty();

  public SodiumSceneView(LevelRenderer renderer) {
    this.renderer = renderer;
  }

  public int update(SodiumViewCamera state, Viewport viewport, float distance, boolean spectator,
      boolean occlusionCulling, long revision) {
    position = state.position();
    var transform = viewport.getTransform();
    cullOrigin = new Vec3(transform.x, transform.y, transform.z);
    footprint = CullingFootprint.capture(state);
    this.distance = distance;
    this.spectator = spectator;
    this.occlusionCulling = occlusionCulling;
    this.revision = revision;
    visible.clear();
    traversed.clear();
    return ++frame;
  }

  private boolean matches(SodiumViewCamera state, float distance, boolean spectator, long revision) {
    if (this.revision != revision || !state.position().equals(position)
        || this.distance != distance || this.spectator != spectator) return false;
    return footprint.matches(state);
  }

  public boolean matches(SodiumViewCamera state, long revision) {
    return matches(state, distance, spectator, revision);
  }

  public boolean matches(SodiumViewCamera state, Viewport viewport, float distance, boolean spectator,
      boolean occlusionCulling, long revision) {
    if (this.occlusionCulling != occlusionCulling || !matches(state, distance, spectator, revision)) return false;
    var transform = viewport.getTransform();
    return cullOrigin.x == transform.x && cullOrigin.y == transform.y && cullOrigin.z == transform.z;
  }

  public static SodiumSceneView culling() {
    var view = culling;
    return view != null && RenderSystem.isOnRenderThread() ? view : null;
  }

  public boolean needsRevisitForPendingUpdates() {
    return needsRevisitForPendingUpdates;
  }

  public void cull(BooleanSupplier action) {
    RenderSystem.assertOnRenderThread();
    traversal = ++nextTraversal;
    culling = this;
    try {
      needsRevisitForPendingUpdates = action.getAsBoolean();
    } finally {
      culling = null;
    }
  }

  public long traversal() {
    return traversal;
  }

  public void addVisible(RenderSection section, int flags) {
    visible.put(section, visible.getInt(section) | flags);
  }

  public void markTraversed(RenderSection section) {
    traversed.add(section);
  }

  public void populatePrimary(SectionCollector primary, int frame) {
    for (var section : traversed) section.setLastVisibleFrame(frame);
    for (var entry : visible.reference2IntEntrySet()) {
      primary.visitWithFlags(entry.getKey(), entry.getIntValue());
    }
  }

  public boolean shows(RenderSection section) {
    return visible.containsKey(section);
  }

  public static boolean meshReady(RenderSection section) {
    return section.isBuilt() && !section.isDisposed() && section.getPendingUpdate() == 0
        && section.getRunningJob() == null;
  }

  public boolean meshesReady() {
    for (var section : visible.keySet())
      if (!meshReady(section)) return false;
    return true;
  }

  public Vec3 position() {
    return position;
  }

  public int frame() {
    return frame;
  }

  public SortedRenderLists prepareLists(SectionCollector source, Viewport eye) {
    var section = eye.getChunkCoord();
    if (collector != source || !section.equals(eyeSection)) {
      lists = source.createRenderLists(eye);
      collector = source;
      eyeSection = section;
    }
    return lists;
  }

  public record CullingFootprint(Matrix4f matrix, PortalCullPlane exit, PortalTerrainWindow window,
      Vec3 preparationCell) {
    public static CullingFootprint capture(SodiumViewCamera camera) {
      var frustum = (PortalFrustumState) camera.frustum();
      return new CullingFootprint(new Matrix4f(frustum.portalix$cullingMatrix()),
          frustum.portalix$exitPlane(), frustum.portalix$terrainWindow(), frustum.portalix$preparationCell());
    }

    public boolean matches(SodiumViewCamera camera) {
      if (camera.frustum() == null) return false;
      var frustum = (PortalFrustumState) camera.frustum();
      return matrix.equals(frustum.portalix$cullingMatrix())
          && Objects.equals(exit, frustum.portalix$exitPlane())
          && Objects.equals(window, frustum.portalix$terrainWindow())
          && Objects.equals(preparationCell, frustum.portalix$preparationCell());
    }
  }
}
