package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumPortalIndices.Order;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import net.caffeinemc.mods.sodium.client.gl.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.gl.device.RenderDevice;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;

// Sodium 0.6 builds each draw command from the current region's mesh data. A view
// can select its own index range in that same arena without replacing the native
// range or keeping a second, CPU-side copy of every sorted portal mesh.
public final class SodiumLegacyIndices {
  private record Upload(Order order, PendingUpload upload) {}

  private static final Long2ObjectOpenHashMap<Order> selected = new Long2ObjectOpenHashMap<>();
  private static final ArrayList<Upload> uploads = new ArrayList<>();
  private static final ArrayList<Order> updates = new ArrayList<>();

  private SodiumLegacyIndices() {}

  static void select(long mesh, Order order) {
    selected.put(mesh, order);
    if (order.output == null) return;
    if (order.allocation == null) uploads.add(new Upload(order, new PendingUpload(order.output.getIndexBuffer())));
    else updates.add(order);
  }

  static void upload(RenderRegion region, RenderRegionManager regions) {
    if (uploads.isEmpty() && updates.isEmpty()) return;
    var commands = RenderDevice.INSTANCE.createCommandList();
    var arena = region.getResources().getIndexArena();
    if (!uploads.isEmpty()) {
      if (arena.upload(commands, uploads.stream().map(Upload::upload))) region.refreshIndexedTesselation(commands);
      for (var entry : uploads) {
        entry.order.allocation = entry.upload.getResult();
        entry.order.uploaded();
      }
      uploads.clear();
    }
    if (!updates.isEmpty()) {
      // Allocate first: growth can relocate the destination of every in-place update.
      var staging = regions.getStagingBuffer();
      for (var order : updates)
        staging.enqueueCopy(commands, order.output.getIndexBuffer().getDirectBuffer(), arena.getBufferObject(),
            order.allocation.getOffset() * Integer.BYTES);
      staging.flush(commands);
      for (var order : updates) order.uploaded();
      updates.clear();
    }
  }

  public static long offset(long mesh, long original) {
    if (selected.isEmpty()) return original;
    var order = selected.get(mesh);
    // Uploads can compact the arena, including segments already selected for this draw.
    return order == null ? original : order.allocation.getOffset();
  }

  static void transfer(Order order, SectionRenderDataStorage storage, int sectionIndex) {
    // Both ranges belong to this region's index arena. Sodium releases the old range
    // and takes care of subsequent arena moves and native sorts for the new one.
    storage.setIndexData(sectionIndex, order.allocation);
    order.allocation = null;
  }

  static void clear() {
    selected.clear();
    uploads.clear();
    updates.clear();
  }
}
