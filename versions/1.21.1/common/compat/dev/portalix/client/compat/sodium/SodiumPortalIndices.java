package dev.portalix.client.compat.sodium;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.portal.scene.PortalSceneManager;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.caffeinemc.mods.sodium.client.gl.arena.GlBufferSegment;
import net.caffeinemc.mods.sodium.client.gl.device.RenderDevice;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkSortOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderSortingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.SectionPos;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class SodiumPortalIndices {
  private static final boolean SEPARATE_INDICES = !SodiumRenderVersions.SECTION_COLLECTORS;
  private static final Map<RenderSection, Orders> cache = new IdentityHashMap<>();
  private static final PrimaryOrders primary = new PrimaryOrders();
  private static final CancellationToken IMMEDIATE = new CancellationToken() {
    @Override public boolean isCancelled() { return false; }
    @Override public void setCancelled() { throw new UnsupportedOperationException(); }
  };

  private static boolean selectingOrder;

  private SodiumPortalIndices() {}

  public static boolean selectingOrder() {
    return RenderSystem.isOnRenderThread() && selectingOrder;
  }

  static final class PrimaryOrders {
    final Set<RenderSection> pending = Collections.newSetFromMap(new IdentityHashMap<>());
    private final LongOpenHashSet hidden = new LongOpenHashSet();
    private final LongOpenHashSet transferred = new LongOpenHashSet();
    private int lastFrameBeforeCrossing = -1;
    private boolean arriving;

    void exchange(int frame, Collection<RenderSection> cached) {
      lastFrameBeforeCrossing = frame;
      arriving = true;
      pending.addAll(cached);
      // A rapid return may happen before the reverse portal ever draws. The transferred
      // range now belongs to Sodium and no longer appears in the portal cache.
      hidden.addAll(transferred);
      transferred.clear();
    }

    boolean uploaded(ChunkSortOutput result) {
      // A reused index buffer changes neither the current order nor any outstanding correction.
      if (result.isReusingUploadedIndexData()) return false;
      var section = result.render;
      remove(section);
      if (lastFrameBeforeCrossing >= 0 && result.submitTime <= lastFrameBeforeCrossing) {
        // Sodium uploads before it installs the replacement mesh on the section. Keep the entire
        // native build, then correct only its index order against the new eye at the next draw.
        var data = result instanceof ChunkBuildOutput build ? build.translucentData : section.getTranslucentData();
        if (data instanceof DynamicData) pending.add(section);
      }
      return true;
    }

    void defer(RenderSection section) {
      hidden.add(position(section));
    }

    void visible(RenderSection section) {
      // An unprepared exit can expose a section last sorted by Sodium for an unknown eye.
      // Check dynamic sections once on arrival. The draw reuses matching native or portal data.
      if ((arriving && section.getTranslucentData() instanceof DynamicData)
          || (!hidden.isEmpty() && hidden.remove(position(section)))) pending.add(section);
    }

    boolean needsRestore() {
      arriving = false;
      return !pending.isEmpty();
    }

    void resolved(RenderSection section) {
      long position = position(section);
      hidden.remove(position);
      transferred.add(position);
    }

    void remove(RenderSection section) {
      pending.remove(section);
      if (hidden.isEmpty() && transferred.isEmpty()) return;
      long position = position(section);
      hidden.remove(position);
      transferred.remove(position);
    }

    void clear() {
      pending.clear();
      hidden.clear();
      transferred.clear();
      lastFrameBeforeCrossing = -1;
      arriving = false;
    }

    private static long position(RenderSection section) {
      return SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ());
    }
  }

  static void exchangePrimary(int frame) {
    if (SEPARATE_INDICES) primary.exchange(frame, cache.keySet());
  }

  static void visit(RenderSection section) {
    if (!SEPARATE_INDICES || (!primary.arriving && primary.hidden.isEmpty()) || PortalSceneManager.isPortalView()) return;
    primary.visible(section);
  }

  static final class Order {
    Vector3d eye;
    ChunkSortOutput output;
    GlBufferSegment allocation;

    void update(Vector3d eye, ChunkSortOutput output) {
      if (this.output != null) this.output.destroy();
      if (allocation != null && allocation.getLength() * Integer.BYTES != output.getIndexBuffer().getLength()) {
        allocation.delete();
        allocation = null;
      }
      this.eye = eye;
      this.output = output;
    }

    void uploaded() {
      output.destroy();
      output = null;
    }

    void close() {
      if (output != null) output.destroy();
      if (allocation != null) allocation.delete();
    }

    boolean matches(RenderSection section, Vector3d next) {
      if (eye.equals(next)) return true;
      var planes = ((SodiumSortPlanes) section.getTranslucentData()).portalix$sortPlanes();
      return sameCell(section, eye, next, planes);
    }

    static boolean sameCell(RenderSection section, Vector3dc eye, Vector3dc next, float[][] planes) {
      if (planes == null) return false;
      for (int i = 0; i < planes.length; i++) {
        if (planes[i] == null) continue;
        int axis = i % 3;
        int origin = switch (axis) {
          case 0 -> section.getOriginX();
          case 1 -> section.getOriginY();
          default -> section.getOriginZ();
        };
        float a = (float) (eye.get(axis) - origin);
        float b = (float) (next.get(axis) - origin);
        if (Arrays.binarySearch(planes[i], i < 3 ? a : -a)
            != Arrays.binarySearch(planes[i], i < 3 ? b : -b)) return false;
      }
      return true;
    }
  }

  private static boolean nativeMatches(RenderSection section, Vector3d eye) {
    var data = (SodiumSortPlanes) section.getTranslucentData();
    var nativeEye = data.portalix$nativeEye();
    return nativeEye != null && (nativeEye.equals(eye)
        || Order.sameCell(section, nativeEye, eye, data.portalix$sortPlanes()));
  }

  private static final class Orders {
    final Map<LevelRenderer, Order> views = new IdentityHashMap<>();
    Order selected;
    Order primary;

    Order matchingView(RenderSection section, Vector3d eye) {
      if (selected != null && selected.matches(section, eye)) return selected;
      // Another portal (including the reverse view) may have drawn last.
      for (var order : views.values())
        if (order != selected && order.matches(section, eye)) return order;
      return null;
    }

    void clear() {
      if (primary != null) primary.close();
      for (var order : views.values()) order.close();
    }
  }

  private static Order sorted(RenderSection section, Vector3d eye, Order previous) {
    if (previous != null && previous.matches(section, eye)) return previous;
    // The sorting task uses only the captured sorter and eye. Unlike mesh building it
    // needs neither a worker's block renderer nor region buffers.
    ChunkBuilderSortingTask task;
    selectingOrder = true;
    try {
      task = ChunkBuilderSortingTask.createTask(section, section.getLastUploadFrame(), eye);
    } finally {
      selectingOrder = false;
    }
    var output = task.execute(null, IMMEDIATE);
    var order = previous == null ? new Order() : previous;
    order.update(eye, output);
    return order;
  }

  public static void prepare(RenderRegionManager regions, SortedRenderLists lists,
      double x, double y, double z) {
    if (!PortalSceneManager.isPortalView()) {
      if (primary.needsRestore()) restore(regions, new Vector3d(x, y, z));
      return;
    }
    var renderer = Minecraft.getInstance().levelRenderer;
    var eye = new Vector3d(x, y, z);
    var uploads = SEPARATE_INDICES ? null : new ArrayList<BuilderTaskOutput>();
    for (var it = lists.iterator(true); it.hasNext(); ) {
      var list = it.next();
      var region = list.getRegion();
      var storage = region.getStorage(DefaultTerrainRenderPasses.TRANSLUCENT);
      if (storage == null) continue;
      var sections = list.sectionsWithGeometryIterator(true);
      if (sections == null) continue;
      while (sections.hasNext()) {
        var section = region.getSection(sections.nextByteAsInt());
        if (section == null || !(section.getTranslucentData() instanceof DynamicData)) continue;
        var orders = cache.get(section);
        // Different views can be in the same BSP cell. Keep the existing GPU order
        // until an eye crosses a partition, even if the owning renderer changes.
        if (orders != null && orders.selected != null && orders.selected.matches(section, eye)) {
          if (SEPARATE_INDICES)
            SodiumLegacyIndices.select(storage.getDataPointer(section.getSectionIndex()), orders.selected);
          else if (orders.selected != orders.primary) primary.pending.add(section);
          continue;
        }
        if (SEPARATE_INDICES && nativeMatches(section, eye)) continue;
        if (orders == null) {
          orders = new Orders();
          cache.put(section, orders);
        }
        var order = sorted(section, eye, orders.views.get(renderer));
        orders.views.put(renderer, order);
        orders.selected = order;
        if (SEPARATE_INDICES) {
          SodiumLegacyIndices.select(storage.getDataPointer(section.getSectionIndex()), order);
        } else {
          primary.pending.add(section);
          uploads.add(order.output);
        }
      }
      if (SEPARATE_INDICES) SodiumLegacyIndices.upload(region, regions);
    }
    if (uploads != null && !uploads.isEmpty()) regions.uploadResults(RenderDevice.INSTANCE.createCommandList(), uploads);
  }

  public static void finish() {
    if (SEPARATE_INDICES) SodiumLegacyIndices.clear();
  }

  private static void restore(RenderRegionManager regions, Vector3d eye) {
    var uploads = new ArrayList<BuilderTaskOutput>();
    try {
      // Only sections shared with the primary view need a synchronous sort.
      for (var it = primary.pending.iterator(); it.hasNext(); ) {
        var section = it.next();
        if (!SodiumTerrainIntegration.visible(section)) {
          // A hidden section must not pin its mesh or cost a scan on each subsequent frame.
          if (SEPARATE_INDICES) {
            primary.defer(section);
            it.remove();
          }
          continue;
        }
        it.remove();
        var orders = cache.get(section);
        if (SEPARATE_INDICES) {
          primary.resolved(section);
          if (nativeMatches(section, eye)) continue;
          var incoming = orders == null ? null : orders.matchingView(section, eye);
          if (incoming != null) {
            // On crossing, the portal already has precisely the order needed by
            // the new primary eye. Transfer ownership without another sort or copy.
            var storage = section.getRegion().getStorage(DefaultTerrainRenderPasses.TRANSLUCENT);
            SodiumLegacyIndices.transfer(incoming, storage, section.getSectionIndex());
            ((SodiumSortPlanes) section.getTranslucentData()).portalix$nativeEye(eye);
            orders.views.values().remove(incoming);
            if (orders.selected == incoming) orders.selected = null;
            if (orders.views.isEmpty()) cache.remove(section);
            continue;
          }
        } else if (orders != null && orders.selected != null && orders.selected.matches(section, eye)) continue;
        var order = sorted(section, eye, orders == null ? null : orders.primary);
        if (!SEPARATE_INDICES && orders != null) {
          orders.primary = order;
          orders.selected = order;
        }
        uploads.add(order.output);
      }
      if (!uploads.isEmpty()) regions.uploadResults(RenderDevice.INSTANCE.createCommandList(), uploads);
      if (SEPARATE_INDICES)
        for (var upload : uploads) ((SodiumSortPlanes) upload.render.getTranslucentData()).portalix$nativeEye(eye);
    } finally {
      for (var upload : uploads)
        if (SEPARATE_INDICES || !cache.containsKey(upload.render)) upload.destroy();
    }
  }

  public static void uploaded(Collection<BuilderTaskOutput> results) {
    if (!SEPARATE_INDICES && cache.isEmpty() && primary.pending.isEmpty()) return;
    for (var result : results) {
      if (!(result instanceof ChunkSortOutput sort) || !primary.uploaded(sort)) continue;
      if (result instanceof ChunkBuildOutput) clearCache(result.render);
      else {
        // Sodium's native async sort supersedes the mesh order. The result does
        // not expose the worker's eye, so don't assume the current one matches.
        if (SEPARATE_INDICES && result.render.getTranslucentData() instanceof SodiumSortPlanes data)
          data.portalix$nativeEye(null);
        if (!SEPARATE_INDICES) {
          var orders = cache.get(result.render);
          if (orders != null) orders.selected = null;
        }
      }
    }
  }

  public static void remove(RenderSection section) {
    primary.remove(section);
    clearCache(section);
  }

  private static void clearCache(RenderSection section) {
    var orders = cache.remove(section);
    if (orders != null) orders.clear();
  }

  static void release(LevelRenderer renderer) {
    for (var it = cache.values().iterator(); it.hasNext(); ) {
      var orders = it.next();
      var order = orders.views.remove(renderer);
      if (order == null) continue;
      if (orders.selected == order) orders.selected = null;
      order.close();
      if (orders.views.isEmpty()) {
        orders.clear();
        it.remove();
      }
    }
  }

  static void clear() {
    for (var orders : cache.values()) orders.clear();
    cache.clear();
    primary.clear();
  }
}
