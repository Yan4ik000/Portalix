package dev.portalix.client.portal.terrain;

import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import dev.portalix.client.portal.scene.PortalSceneManager;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.BitSet;
import java.util.Objects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class PortalTerrainViewArea extends ViewArea {
  private final PortalRenderSections storage;
  private final BitSet reached = new BitSet();
  private long prepared = -1;
  private long proofFrame = Long.MIN_VALUE;
  private boolean occlusionReady;
  private boolean allColumnsLoaded;
  private boolean smartCull;
  private PortalCullPlane exit;
  private PortalTerrainWindow footprint;
  private final Matrix4f culling = new Matrix4f();
  private Vec3 eye;
  private Vec3 preparationCell;
  private final ObjectArrayList<RenderSection> drawn = new ObjectArrayList<>();
  private Frustum lastRaster;
  private SectionPos center;
  private volatile int radius;

  public void radius(int next) {
    if (radius == next) return;
    radius = next;
    prepared = -1;
  }

  @Override
  public int getViewDistance() {
    return radius;
  }

  public PortalTerrainViewArea(SectionRenderDispatcher dispatcher, ClientLevel level,
      int radius, LevelRenderer renderer, PortalTerrainViewArea owner, SectionPos center) {
    super(dispatcher, level, radius, renderer);
    this.radius = radius;
    this.center = center;
    this.storage = owner == null
        ? new PortalRenderSections(level.getMinSection(), level.getMaxSection() - 1,
            (index, node) -> {
              var section = dispatcher.new RenderSection(index, SectionPos.x(node) * 16,
                  SectionPos.y(node) * 16, SectionPos.z(node) * 16);
              // Only this layer shares sorted geometry between cameras.
              var glass = (PortalTerrainBufferAccess) section.getBuffer(RenderType.translucent());
              glass.portalix$sortSpace(PortalSortSpace.current());
              return section;
            },
            chunk -> level.getChunkSource().hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)))
        : owner.storage;
  }

  @Override
  protected void createSections(SectionRenderDispatcher dispatcher) {
    sections = new RenderSection[0];
  }

  public PortalRenderSections storage() {
    return storage;
  }

  @Override
  public RenderSection getRenderSectionAt(BlockPos position) {
    return getRenderSection(SectionPos.asLong(position));
  }

  public RenderSection getRenderSection(long node) {
    var position = getCameraSectionPos();
    int radius = getViewDistance();
    if (Math.abs(SectionPos.x(node) - position.x()) > radius
        || Math.abs(SectionPos.z(node) - position.z()) > radius) return null;
    return storage.getExisting(node);
  }

  @Override
  public void setDirty(int x, int y, int z, boolean fromPlayer) {
    var section = storage.getExisting(SectionPos.asLong(x, y, z));
    if (section != null) {
      section.setDirty(fromPlayer);
      // A pending rebuild no longer proves occlusion. Its old mesh still determines connectivity
      // until publication, unless the column occupancy changed already.
      proofFrame = Long.MIN_VALUE;
    }
  }

  void reached(int index) {
    reached.set(index);
  }

  public void compiled(int x, int y, int z) {
    if (prepared < 0 || !smartCull || y < storage.minY() || y > storage.maxY()) return;
    // A mesh can change connectivity only where the previous walk reached it.
    // Occupancy changes advance the terrain revision independently.
    int dx = x - center.x() + radius;
    int dz = z - center.z() + radius;
    int diameter = radius * 2 + 1;
    if (dx < 0 || dx >= diameter || dz < 0 || dz >= diameter) return;
    int height = storage.maxY() - storage.minY() + 1;
    int index = (dx * diameter + dz) * height + y - storage.minY();
    if (reached.get(index)) prepared = -1;
  }

  @Override
  public void repositionCamera(double x, double z) {
    // Vanilla passes the player's position even when a portal camera is active.
    var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
    repositionCamera(SectionPos.of(PortalSceneManager.terrainOrigin(camera.getPosition())));
  }

  public void repositionCamera(SectionPos position) {
    if (center.equals(position)) return;
    center = position;
    prepared = -1;
  }

  public SectionPos getCameraSectionPos() {
    return center;
  }

  public boolean prepare(long revision, Vec3 position, PortalFrustumState window, boolean smartCull) {
    // The arrival frustum already covers every eye position in a cell. Its traversal origin
    // stays at the exit; only the full-resolution raster camera moves within that cell.
    var cell = window.portalix$preparationCell();
    var matrix = window.portalix$cullingMatrix();
    if (prepared == revision && smartCull == this.smartCull
        && Objects.equals(window.portalix$exitPlane(), exit)
        && Objects.equals(window.portalix$terrainWindow(), footprint)
        && Objects.equals(cell, preparationCell) && (cell != null || position.equals(eye))
        && culling.equals(matrix, 0)) return false;
    // allChanged can replace the view area after camera setup and before the first traversal.
    repositionCamera(SectionPos.of(PortalSceneManager.terrainOrigin(position)));
    if (prepared != revision) allColumnsLoaded = false;
    proofFrame = Long.MIN_VALUE;
    lastRaster = null;
    drawn.clear();
    reached.clear();
    prepared = revision;
    this.smartCull = smartCull;
    exit = window.portalix$exitPlane();
    footprint = window.portalix$terrainWindow();
    preparationCell = cell;
    eye = position;
    culling.set(matrix);
    return true;
  }

  public ObjectArrayList<RenderSection> drawSections(ObjectArrayList<RenderSection> prepared, Frustum raster) {
    if (lastRaster == raster) return drawn;
    drawn.clear();
    for (var section : prepared)
      if (raster.isVisible(section.getBoundingBox())) drawn.add(section);
    lastRaster = raster;
    return drawn;
  }

  public boolean canOcclude(LevelRenderer renderer, PortalCameraRenderState camera) {
    if (PortalSceneManager.hasPendingTerrainChanges()) return false;
    long frame = PortalFrameTerrainBudget.frame();
    if (proofFrame != frame) {
      proofFrame = frame;
      occlusionReady = PortalTerrainDemand.vanillaMeshesReady(renderer, camera.pos, camera.cullFrustum);
      // A complete set survives a camera turn. If even one missing column
      // was behind the camera, the next frustum needs its own test.
      if (occlusionReady && !allColumnsLoaded) {
        var residency = PortalTerrainDemand.residency(camera.pos, camera.cullFrustum);
        allColumnsLoaded = residency == PortalTerrainDemand.Residency.COMPLETE;
        occlusionReady = residency != PortalTerrainDemand.Residency.MISSING;
      }
    }
    return occlusionReady;
  }

  @Override
  public void releaseAllBuffers() {
    if (!PortalSceneManager.isPortalView()) storage.clear(RenderSection::releaseBuffers);
  }
}
