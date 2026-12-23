package dev.portalix.client.compat.sodium.v08;

import dev.portalix.client.compat.sodium.SodiumIndexCache;
import dev.portalix.client.compat.sodium.SodiumIndexSort;
import dev.portalix.client.compat.sodium.SodiumTopoSorterAccess;
import dev.portalix.client.mixin.compat.sodium.v08.BufferArenaAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import net.caffeinemc.mods.sodium.client.gl.arena.GlBufferSegment;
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
  private static final SodiumIndexCache<Entry> CACHE = new SodiumIndexCache<>(Entry::new,
      region -> region.clearCachedBatchFor(DefaultTerrainRenderPasses.TRANSLUCENT));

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
      if (region.getStorage(DefaultTerrainRenderPasses.TRANSLUCENT) == null
          || unchanged && region.getCachedBatch(DefaultTerrainRenderPasses.TRANSLUCENT).isFilled)
        continue;
      var sections = list.sectionsWithGeometryIterator(true);
      if (sections == null) continue;
      try {
        while (sections.hasNext()) {
          var section = region.getSection(sections.nextByteAsInt());
          if (section == null) continue;
          var entry = view.entry(section);
          if (entry == null) continue;
          entry.prepare(section, camera, uploads, updates);
          view.track(entry);
        }
        if (!uploads.isEmpty()) {
          if (region.getResources().getIndexArena()
              .upload(commands, uploads.stream().map(Upload::upload), region.getFillFractionInv())) {
            region.refreshIndexedTesselation(commands);
            ((SodiumRegionViews) region).portalix$invalidateAll(DefaultTerrainRenderPasses.TRANSLUCENT);
          }
          for (var upload : uploads) upload.entry.allocation = upload.upload.getResult();
          region.clearCachedBatchFor(DefaultTerrainRenderPasses.TRANSLUCENT);
        }
        if (!updates.isEmpty()) {
          // New allocations can relocate the arena and existing segments before these copies.
          var allocator = region.getResources().getIndexArena();
          var staging = ((BufferArenaAccessor) allocator).portalix$staging();
          var buffer = allocator.getBufferObject();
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
    var section = region.getSection(sectionIndex);
    var entry = CACHE.get(Minecraft.getInstance().levelRenderer, section);
    return entry == null || entry.allocation == null ? -1 : entry.allocation.getOffset();
  }

  public static void remove(RenderSection section) {
    CACHE.remove(section);
  }

  public static void remove(RenderRegion region) {
    for (int index = 0; index < RenderRegion.REGION_SIZE; index++) {
      var section = region.getSection(index);
      if (section != null) remove(section);
    }
  }

  public static void close(LevelRenderer renderer) {
    CACHE.close(renderer);
  }

  public static void geometryChanged() {
    CACHE.geometryChanged();
  }

  private static final class Entry extends SodiumIndexSort<SodiumViewSortTask> {
    GlBufferSegment allocation;

    Entry(DynamicData source) {
      super(source, false);
    }

    void prepare(
        RenderSection section,
        Vec3 position,
        ArrayList<Upload> uploads,
        ArrayList<IndexUpdate> updates) {
      var indices = collect();
      if (indices != null) {
        var data = new NativeBuffer(indices.length);
        data.getDirectBuffer().put(0, indices);
        if (allocation == null) {
          uploads.add(new Upload(this, data, new PendingUpload(data)));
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
  }

  private record Upload(Entry entry, NativeBuffer data, PendingUpload upload) {}

  private record IndexUpdate(Entry entry, NativeBuffer data) {}
}
