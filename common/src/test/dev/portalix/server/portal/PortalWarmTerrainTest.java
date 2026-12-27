package dev.portalix.server.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.PortalViewTransition;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PortalWarmTerrainTest {
  @BeforeAll static void bootstrap() {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  @Test void firstArrivalKeepsDeliveredPreviewUntilNativeTicketsTakeOver() {
    var source = new ChunkPos(0, 0);
    var target = new ChunkPos(100, 0);
    long exit = ChunkPositions.pack(target);
    long stale = ChunkPositions.pack(101, 0);
    long unrelated = ChunkPositions.pack(120, 0);
    var tickets = new LongOpenHashSet();
    var replacements = new LongOpenHashSet();
    var terrain = new PortalWarmTerrain(tickets::add, replacements::contains, tickets::remove);
    terrain.crossed(source, target, ChunkTrackingView.of(source, 32), 32, 32, 8, 8, 0,
        LongOpenHashSet.of(exit, stale, unrelated), key -> key != stale);

    assertEquals(LongOpenHashSet.of(exit), tickets);
    terrain.advance(PortalViewTransition.LOAD_DELAY_TICKS, 32);
    assertTrue(terrain.contains(exit));
    replacements.add(exit);
    terrain.advance(PortalViewTransition.LOAD_DELAY_TICKS + 1, 32);
    assertFalse(terrain.contains(exit));
    assertTrue(tickets.isEmpty());
  }

  @Test void overlappingViewsShareOneTicketAndKeepTheFarSideOfTheExit() {
    var source = new ChunkPos(0, 0);
    var target = new ChunkPos(28, 0);
    var primary = ChunkTrackingView.of(source, 32);
    long shared = ChunkPositions.pack(target);
    long farSide = ChunkPositions.pack(36, 0);
    assertTrue(primary.contains(target));
    assertFalse(primary.contains(36, 0));
    var tickets = new LongOpenHashSet();
    var terrain = new PortalWarmTerrain(key -> assertTrue(tickets.add(key)), key -> true,
        key -> assertTrue(tickets.remove(key)));
    var delivered = LongOpenHashSet.of(shared, farSide);
    terrain.crossed(source, target, primary, 32, 32, 8, 8, 0, delivered, key -> true);
    assertEquals(delivered, tickets);

    terrain.crossed(target, source, ChunkTrackingView.of(target, 8), 32, 8, 8, 8, 1, delivered, key -> true);
    assertEquals(delivered, tickets);
    terrain.clear(key -> assertTrue(tickets.remove(key)));
    assertTrue(tickets.isEmpty());
  }
}
