package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.mixin.compat.sodium.LevelRendererAccessor;
import dev.portalix.client.mixin.compat.sodium.SodiumWorldRendererAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;

public interface SodiumTerrainMeshes extends TerrainIntegration {
  interface Access {
    BooleanSupplier portalix$meshCurrent(int x, int y, int z, boolean placing);
    int portalix$meshRevision();
  }

  final class Changes {
    private static final class Change {
      int firstBuild = -1;
      boolean published;
    }

    private final Map<RenderSection, List<Change>> waiting = new WeakHashMap<>();
    private int revision;

    public int revision() {
      return revision;
    }

    public BooleanSupplier current(RenderSection section, boolean placing) {
      if (section.isDisposed() || !placing && !section.isBuilt()) return () -> false;
      var change = new Change();
      waiting.computeIfAbsent(section, ignored -> new ArrayList<>()).add(change);
      return () -> !change.published && !section.isDisposed();
    }

    public void captured(RenderSection section, int frame) {
      var changes = waiting.get(section);
      if (changes == null) return;
      for (var change : changes) if (change.firstBuild < 0) change.firstBuild = frame;
    }

    public void published(RenderSection section, int frame) {
      var changes = waiting.get(section);
      if (changes == null) return;
      // An older job may finish after the block changed. A newer capture may
      // also supersede the first one before its results make it to the GPU.
      if (changes.removeIf(change -> {
        if (change.firstBuild < 0 || frame < change.firstBuild) return false;
        change.published = true;
        return true;
      })) revision++;
      if (changes.isEmpty()) waiting.remove(section);
    }
  }

  @Override
  default void attach(LevelRenderer renderer, LevelRenderer owner) {
    // All views share the tracker, worker pool, uploaded region buffers and update queue.
    ((LevelRendererAccessor) renderer)
        .portalix$renderer(((LevelRendererExtension) owner).sodium$getWorldRenderer());
  }

  @Override
  default BooleanSupplier meshCurrent(LevelRenderer renderer, BlockPos pos, boolean placing) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    var manager = world == null ? null : ((SodiumWorldRendererAccessor) world).portalix$sections();
    if (manager == null) return () -> false;
    var pending = ((Access) manager).portalix$meshCurrent(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4, placing);
    return () -> ((LevelRendererExtension) renderer).sodium$getWorldRenderer() == world
        && ((SodiumWorldRendererAccessor) world).portalix$sections() == manager && pending.getAsBoolean();
  }
}
