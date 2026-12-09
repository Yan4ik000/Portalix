package dev.portalix.client.compat.minecraft;

import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.client.portal.scene.SceneTerrainChanges;
import dev.portalix.client.portal.terrain.PortalTerrainColumns;
import dev.portalix.client.world.RetainedChunkStorage;
import dev.portalix.compat.minecraft.ChunkPositions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class MinecraftPortalChunks {
  public interface Access {
    MinecraftPortalChunks portalix$chunks();
  }

  private final RetainedChunkStorage<LevelChunk> overflow = new RetainedChunkStorage<>();
  private final SceneTerrainChanges changes = new SceneTerrainChanges();
  private final @Nullable PortalTerrainColumns columns;
  private @Nullable List<LevelChunk> loaded;

  public MinecraftPortalChunks(ClientLevel level) {
    columns = PortalTerrainBackend.usesVanillaChunkEvents()
        ? new PortalTerrainColumns(level.getMinSectionY(), level.getMaxSectionY() - level.getMinSectionY() + 1)
        : null;
  }

  public @Nullable PortalTerrainColumns columns() {
    return columns;
  }

  public @Nullable LevelChunk find(@Nullable LevelChunk slot, int x, int z) {
    if (slot != null && ChunkPositions.x(slot.getPos()) == x && ChunkPositions.z(slot.getPos()) == z) return slot;
    return overflow.get(ChunkPositions.pack(x, z));
  }

  public List<LevelChunk> loaded(AtomicReferenceArray<LevelChunk> slots) {
    if (loaded == null) {
      var chunks = new ArrayList<>(overflow.values());
      for (int i = 0; i < slots.length(); i++) {
        var chunk = slots.get(i);
        if (chunk != null) chunks.add(chunk);
      }
      loaded = List.copyOf(chunks);
    }
    return loaded;
  }

  public void retain(LevelChunk chunk) {
    overflow.put(ChunkPositions.pack(chunk.getPos()), chunk);
  }

  public boolean forget(LevelChunk chunk) {
    long key = ChunkPositions.pack(chunk.getPos());
    return overflow.get(key) == chunk && overflow.remove(key) != null;
  }

  public void updateColumn(LevelChunk chunk) {
    var pos = chunk.getPos();
    if (columns != null) columns.replace(ChunkPositions.x(pos), ChunkPositions.z(pos), chunk.getSections());
  }

  public void added(ChunkPos pos) {
    loaded = null;
    long key = ChunkPositions.pack(pos);
    changes.removedLoadedChunks.remove(key);
    changes.addedLoadedChunks.add(key);
    PortalViewReadiness.chunkLoaded();
  }

  public void removed(ChunkPos pos) {
    loaded = null;
    long key = ChunkPositions.pack(pos);
    changes.addedLoadedChunks.remove(key);
    changes.removedLoadedChunks.add(key);
    if (columns != null) columns.remove(ChunkPositions.x(pos), ChunkPositions.z(pos));
    PortalViewReadiness.chunkForgotten(pos);
  }

  public void sectionChanged(int x, int y, int z, boolean empty) {
    if (columns != null) columns.setEmpty(x, y, z, empty);
  }

  public void emptySectionChanged(long section, boolean empty) {
    if (empty) {
      changes.removedEmptySections.remove(section);
      changes.addedEmptySections.add(section);
    } else {
      changes.addedEmptySections.remove(section);
      changes.removedEmptySections.add(section);
    }
  }

  public void drainChanges(SceneTerrainChanges target) {
    target.clear();
    target.addedLoadedChunks.addAll(changes.addedLoadedChunks);
    target.removedLoadedChunks.addAll(changes.removedLoadedChunks);
    target.addedEmptySections.addAll(changes.addedEmptySections);
    target.removedEmptySections.addAll(changes.removedEmptySections);
    changes.clear();
  }
}
