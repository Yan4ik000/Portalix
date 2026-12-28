package dev.portalix.client.portal.terrain;

import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.compat.minecraft.ChunkPositions;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class PortalTerrainColumns {
  private final int minY;
  private final int height;
  private final Long2ObjectOpenHashMap<long[]> columns = new Long2ObjectOpenHashMap<>();

  public PortalTerrainColumns(int minY, int height) {
    this.minY = minY;
    this.height = height;
  }

  public static PortalTerrainColumns current() {
    return ((MinecraftPortalChunks.Access) Minecraft.getInstance().level.getChunkSource()).portalix$chunks().columns();
  }

  public boolean isMissingAt(SectionPos center) {
    int y = center.y() - minY;
    return y >= 0 && y < height && get(center.x(), center.z()) == null;
  }

  public int minY() {
    return minY;
  }

  public long[] get(int x, int z) {
    return columns.get(ChunkPositions.pack(x, z));
  }

  // The sparse terrain walk skips an empty section even if it still has an old mesh.
  public boolean occupied(long section) {
    var column = get(SectionPos.x(section), SectionPos.z(section));
    int index = SectionPos.y(section) - minY;
    return column != null && index >= 0 && index < height
        && (column[index / Long.SIZE] & (1L << (index % Long.SIZE))) != 0;
  }

  public void replace(int x, int z, LevelChunkSection[] sections) {
    var occupied = new long[(height + Long.SIZE - 1) / Long.SIZE];
    for (int i = 0; i < sections.length; i++)
      if (!sections[i].hasOnlyAir()) occupied[i / Long.SIZE] |= 1L << (i % Long.SIZE);
    columns.put(ChunkPositions.pack(x, z), occupied);
  }

  public void remove(int x, int z) {
    columns.remove(ChunkPositions.pack(x, z));
  }

  public void setEmpty(int x, int y, int z, boolean empty) {
    int index = y - minY;
    var occupied = get(x, z);
    if (occupied == null || index < 0 || index >= height) return;
    int word = index / Long.SIZE;
    long bit = 1L << (index % Long.SIZE);
    if (empty) occupied[word] &= ~bit;
    else occupied[word] |= bit;
  }
}
