package dev.portalix.client.compat.minecraft;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.client.portal.terrain.PortalTerrainColumns;
import dev.portalix.client.world.PortalChunkStorageAccess;
import dev.portalix.client.world.RetainedChunkStorage;
import dev.portalix.client.world.SectionLightUpdates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class MinecraftPortalChunks {
  public interface Access {
    MinecraftPortalChunks portalix$chunks();
  }

  private final ClientLevel level;
  private final RetainedChunkStorage<LevelChunk> overflow = new RetainedChunkStorage<>();
  private final SectionLightUpdates lightUpdates = new SectionLightUpdates(overflow);
  private final @Nullable PortalTerrainColumns columns;
  private final SoundColumns soundColumns = new SoundColumns();

  public MinecraftPortalChunks(ClientLevel level) {
    this.level = level;
    columns = PortalTerrainBackend.usesVanillaChunkEvents()
        ? new PortalTerrainColumns(level.getMinSectionY(), level.getMaxSectionY() - level.getMinSectionY() + 1)
        : null;
  }

  public @Nullable PortalTerrainColumns columns() {
    return columns;
  }

  public boolean hasRemoteView() {
    return !overflow.isEmpty() || PortalixClient.hasPortalTerrain(level);
  }

  public @Nullable LevelChunk lookup(PortalChunkStorageAccess ring, int x, int z) {
    return find(ring.portalix$slots().get(ring.portalix$index(x, z)), x, z);
  }

  public @Nullable LevelChunk find(@Nullable LevelChunk slot, int x, int z) {
    if (slot != null && slot.getPos().x() == x && slot.getPos().z() == z) return slot;
    return overflow.get(ChunkPos.pack(x, z));
  }

  SoundColumns.Snapshot soundColumns() {
    return soundColumns.snapshot();
  }

  public @Nullable SectionLightUpdates remoteLightUpdates() {
    return overflow.isEmpty() ? null : lightUpdates;
  }

  public boolean retained(LevelChunk chunk) {
    return overflow.get(chunk.getPos().pack()) == chunk;
  }

  public void retain(LevelChunk chunk) {
    overflow.put(chunk.getPos().pack(), chunk);
  }

  public boolean forget(LevelChunk chunk) {
    long key = chunk.getPos().pack();
    return overflow.get(key) == chunk && overflow.remove(key) != null;
  }

  public void updateColumn(LevelChunk chunk) {
    var pos = chunk.getPos();
    if (columns != null) columns.replace(pos.x(), pos.z(), chunk.getSections());
  }

  public void added(ChunkPos pos) {
    soundColumns.set(pos, true);
    PortalViewReadiness.chunkLoaded();
  }

  public void removed(ChunkPos pos) {
    soundColumns.set(pos, false);
    if (columns != null) columns.remove(pos.x(), pos.z());
    PortalViewReadiness.chunkForgotten(pos);
  }

  public void sectionChanged(int x, int y, int z, boolean empty) {
    if (columns != null) columns.setEmpty(x, y, z, empty);
  }
}
