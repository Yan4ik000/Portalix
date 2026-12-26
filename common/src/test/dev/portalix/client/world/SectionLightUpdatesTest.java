package dev.portalix.client.world;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.compat.minecraft.ChunkPositions;
import java.util.HashSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SectionLightUpdatesTest {
  @BeforeAll static void bootstrap() {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  @Test void mixedRangeStaysWithTheRendererWithoutQueuingItsRemoteHalf() {
    var columns = new RetainedChunkStorage<Object>();
    columns.put(ChunkPositions.pack(-1, 0), new Object());
    var updates = new SectionLightUpdates(columns);
    assertFalse(updates.collect(-1, -4, 0, 0, 20, 0));
    updates.drain((x, y, z) -> fail("Part of a mixed range was batched"));
  }

  @Test void overlappingRemoteUpdatesNotifyEachSectionOnceAcrossVerticalBands() {
    var columns = new RetainedChunkStorage<Object>();
    for (int x = -1; x <= 1; x++)
      for (int z = -1; z <= 1; z++) columns.put(ChunkPositions.pack(x, z), new Object());
    var updates = new SectionLightUpdates(columns);
    assertTrue(updates.collect(-1, -4, -1, 1, 20, 1));
    assertTrue(updates.collect(-1, -1, -1, 1, 1, 1));
    assertTrue(updates.collect(0, 20, 0, 0, 32, 0));
    var expected = new HashSet<Long>();
    for (int x = -1; x <= 1; x++)
      for (int z = -1; z <= 1; z++)
        for (int y = -4; y <= 20; y++) expected.add(SectionPos.asLong(x, y, z));
    for (int y = 21; y <= 32; y++) expected.add(SectionPos.asLong(0, y, 0));
    updates.drain((x, y, z) -> assertTrue(expected.remove(SectionPos.asLong(x, y, z))));
    assertTrue(expected.isEmpty());
    updates.drain((x, y, z) -> fail("Notifications leaked into the next batch"));
  }
}
