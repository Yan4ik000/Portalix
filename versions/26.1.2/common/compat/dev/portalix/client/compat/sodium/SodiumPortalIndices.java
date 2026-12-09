package dev.portalix.client.compat.sodium;

import dev.portalix.client.mixin.compat.sodium.ChunkRenderListAccessor;
import dev.portalix.client.mixin.compat.sodium.RenderRegionAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import net.caffeinemc.mods.sodium.client.gl.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

public final class SodiumPortalIndices {
  public static final int OWNER = Integer.MAX_VALUE;
  private static final SodiumIndexCache<Entry> CACHE = new SodiumIndexCache<>(Entry::new,
      region -> ((SodiumRegionViews) region).portalix$invalidateView(DefaultTerrainRenderPasses.TRANSLUCENT));

  private SodiumPortalIndices() {}

  public static void prepare(CommandList commands, ChunkRenderListIterable lists, CameraTransform transform) {
    var view = CACHE.view(Minecraft.getInstance().levelRenderer);
    var camera = new Vec3(transform.x, transform.y, transform.z);
    boolean unchanged = view.begin(camera);
    var regions = lists.iterator(true);
    var uploads = new ArrayList<Upload>();
    var updates = new ArrayList<IndexUpdate>();
    while (regions.hasNext()) {
      var list = regions.next();
      var region = list.getRegion();
      var arena = (SodiumRegionBuffers) (Object) region;
      if (region.getStorage(DefaultTerrainRenderPasses.TRANSLUCENT) == null
          || unchanged && region.getCachedBatch(DefaultTerrainRenderPasses.TRANSLUCENT).isFilled)
        continue;
      var dynamicSections = ((SodiumDynamicSections) region).portalix$dynamicSections();
      var visibleSections = ((ChunkRenderListAccessor) list).portalix$geometry();
      var sections = ((RenderRegionAccessor) region).portalix$sections();
      try {
        for (int word = 0; word < dynamicSections.length; word++) {
          long remaining = dynamicSections[word] & visibleSections[word];
          while (remaining != 0) {
            int index = word * Long.SIZE + Long.numberOfTrailingZeros(remaining);
            remaining &= remaining - 1;
            var section = sections[index];
            var entry = view.entry(section);
            if (entry == null) continue;
            entry.prepare(section, camera, arena, uploads, updates);
            view.track(entry);
          }
        }
        if (!uploads.isEmpty()) {
          arena.portalix$upload(commands, uploads.stream().map(Upload::upload));
          for (var upload : uploads) upload.entry.allocation = arena.portalix$allocation(upload.upload);
          ((SodiumRegionViews) region)
              .portalix$invalidateView(DefaultTerrainRenderPasses.TRANSLUCENT);
        }
        if (!updates.isEmpty()) {
          // New allocations can relocate the arena and existing segments before these copies.
          var staging = arena.portalix$staging();
          var buffer = region.getResources().getIndexBuffer();
          updates.sort(Comparator.comparingLong(update -> update.entry.allocation.getOffset()));
          for (var update : updates) {
            staging.enqueueCopy(commands, update.data.getDirectBuffer(), buffer,
                update.entry.allocation.getOffset() * Integer.BYTES);
          }
          staging.flush(commands);
        }
      } finally {
        for (var upload : uploads) upload.data.free();
        for (var update : updates) update.data.free();
        uploads.clear();
        updates.clear();
      }
    }
  }

  public static long offset(RenderRegion region, int sectionIndex) {
    var dynamic = ((SodiumDynamicSections) region).portalix$dynamicSections();
    if ((dynamic[sectionIndex >>> 6] & (1L << (sectionIndex & 63))) == 0) return -1;
    var section = ((RenderRegionAccessor) region).portalix$sections()[sectionIndex];
    var entry = CACHE.get(Minecraft.getInstance().levelRenderer, section);
    return entry == null || entry.allocation == null ? -1 : entry.allocation.getOffset();
  }

  public static void remove(RenderSection section) {
    CACHE.remove(section);
  }

  public static void remove(RenderRegion region) {
    for (var section : ((RenderRegionAccessor) region).portalix$sections())
      if (section != null) remove(section);
  }

  public static void close(LevelRenderer renderer) {
    CACHE.close(renderer);
  }

  public static void retarget(LevelRenderer renderer) {
    CACHE.retarget(renderer);
  }

  public static void exchangePrimary(LevelRenderer renderer) {
    CACHE.exchange(Minecraft.getInstance().levelRenderer, renderer, Entry::bind);
  }

  public static void geometryChanged() {
    CACHE.geometryChanged();
  }

  private static final class Entry extends SodiumIndexSort<SodiumViewSortTask> {
    SodiumIndexAllocation allocation;

    Entry(DynamicData source) {
      super(source, true);
    }

    void prepare(
        RenderSection section,
        Vec3 position,
        SodiumRegionBuffers arena,
        ArrayList<Upload> uploads,
        ArrayList<IndexUpdate> updates) {
      var indices = collect();
      if (indices != null) {
        var data = new NativeBuffer(indices.length);
        data.getDirectBuffer().put(0, indices);
        if (allocation == null) {
          uploads.add(new Upload(this, data, arena.portalix$pendingUpload(data)));
        } else {
          updates.add(new IndexUpdate(this, data));
        }
      }
      schedule(section, position);
    }

    @Override
    protected SodiumViewSortTask createTask(RenderSection section, Vector3d camera,
        SodiumTopoSorterAccess.State topology, boolean crossedPlane) {
      return new SodiumViewSortTask(
          section, Minecraft.getInstance().levelRenderer, camera, source, topology, crossedPlane);
    }

    @Override
    protected void enqueue(SodiumViewSortTask task) {
      ((SodiumPrimaryView) SodiumWorldRenderer.instance()).portalix$queueSort(task);
    }

    @Override
    protected void releaseAllocation() {
      if (allocation != null) allocation.delete();
    }

    void bind(LevelRenderer renderer) {
      var pending = task();
      if (pending != null) pending.view = renderer;
    }
  }

  private record Upload(Entry entry, NativeBuffer data, PendingUpload upload) {}

  private record IndexUpdate(Entry entry, NativeBuffer data) {}
}
