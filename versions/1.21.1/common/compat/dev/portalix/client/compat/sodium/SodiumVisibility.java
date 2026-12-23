package dev.portalix.client.compat.sodium;

import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.terrain.PortalOcclusionOpenings;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

// The BFS search frontier drives entity visibility. The accepted subset also drives
// terrain draw lists, pending rebuilds and upload readiness.
public final class SodiumVisibility {
  public interface Collector {
    void visit(RenderSection section);
  }

  public interface DrawCollector {
    void portalix$useLists(DrawLists lists);
  }

  // 0.6 mutates each region's list in place, including during Iris shadows.
  // Only allocate isolated lists on the first exact replay, never while the camera moves.
  public static final class DrawLists {
    private final SectionPos camera;
    private Map<RenderRegion, ChunkRenderList> regions = new IdentityHashMap<>();
    private SortedRenderLists sorted;

    private DrawLists(SectionPos camera) {
      this.camera = camera;
    }

    public ChunkRenderList isolate(ChunkRenderList shared) {
      return regions.computeIfAbsent(shared.getRegion(), ChunkRenderList::new);
    }

    public SortedRenderLists sorted() {
      return sorted;
    }

    public void finish(SortedRenderLists lists) {
      sorted = lists;
      regions = null;
    }
  }

  private final ArrayList<RenderSection> stamped = new ArrayList<>();
  private final ArrayList<RenderSection> accepted = new ArrayList<>();
  private final Matrix4f matrix = new Matrix4f();
  private DrawLists drawLists;
  private PortalTerrainWindow window;
  private PortalCullPlane plane;
  private Vec3 eye;
  private Vec3 origin;
  private SectionPos center;
  private int radius;
  private float distance;
  private boolean occlusion;
  private LongSet openings;

  boolean matches(PortalFrustumState frustum, Vec3 eye, Viewport viewport, float distance, boolean occlusion) {
    var position = viewport.getTransform();
    return openings == PortalOcclusionOpenings.sections() && this.eye.equals(eye)
        && origin.x == position.x && origin.y == position.y && origin.z == position.z
        && this.distance == distance && this.occlusion == occlusion
        && Objects.equals(window, frustum.portalix$terrainWindow())
        && Objects.equals(plane, frustum.portalix$exitPlane())
        && matrix.equals(frustum.portalix$cullingMatrix());
  }

  void begin(PortalFrustumState frustum, Vec3 eye, Viewport viewport, float distance, boolean occlusion) {
    invalidate();
    this.eye = eye;
    var position = viewport.getTransform();
    origin = new Vec3(position.x, position.y, position.z);
    center = viewport.getChunkCoord();
    // Padded bounds can admit the next column. The BFS stamps its neighbours before culling.
    radius = (int) Math.ceil(distance / 16.0) + 2;
    this.distance = distance;
    this.occlusion = occlusion;
    window = frustum.portalix$terrainWindow();
    plane = frustum.portalix$exitPlane();
    matrix.set(frustum.portalix$cullingMatrix());
  }

  void stamp(RenderSection section) {
    stamped.add(section);
  }

  void accept(RenderSection section) {
    accepted.add(section);
  }

  void finish() {
    openings = PortalOcclusionOpenings.sections();
  }

  boolean cached() {
    return openings != null;
  }

  void invalidateColumn(int x, int z) {
    // Above or below the world Sodium starts from the nearest buildable layer.
    if (cached() && Math.abs(x - center.getX()) <= radius && Math.abs(z - center.getZ()) <= radius)
      invalidate();
  }

  void invalidate() {
    openings = null;
    drawLists = null;
    stamped.clear();
    accepted.clear();
  }

  void replay(Collector collector, int frame, SectionPos drawCamera) {
    // Entity visibility also uses sections reached by the BFS before frustum rejection.
    for (int i = 0; i < stamped.size(); i++) stamped.get(i).setLastVisibleFrame(frame);
    if (collector instanceof DrawCollector draw) {
      if (drawLists == null || !drawLists.camera.equals(drawCamera)) drawLists = new DrawLists(drawCamera);
      draw.portalix$useLists(drawLists);
    }
    for (int i = 0; i < accepted.size(); i++) collector.visit(accepted.get(i));
  }
}
