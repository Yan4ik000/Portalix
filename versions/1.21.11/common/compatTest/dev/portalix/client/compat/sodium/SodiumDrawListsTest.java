package dev.portalix.client.compat.sodium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionFlags;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.OcclusionSectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.TreeSectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class SodiumDrawListsTest {
  private static final Viewport LEFT_EYE = viewport(127);
  private static final Viewport SAME_SECTION = viewport(126);
  private static final Viewport RIGHT_EYE = viewport(129);

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void eyeSectionInvalidatesDrawListsWithStableVisibility(boolean fallback) {
    var state = new SodiumSceneView(null);
    var source = collector(fallback);
    var lists = state.prepareLists(source, LEFT_EYE);

    assertSame(lists, state.prepareLists(source, SAME_SECTION));
    assertNotSame(lists, state.prepareLists(source, RIGHT_EYE));
  }

  @Test
  void eyeSectionChangesTranslucentRegionOrderAndInvalidatesBatches() {
    var left = new CountingRegion(0);
    var right = new CountingRegion(1);
    var collector = collector(false);
    collector.getUnsortedRenderLists().addAll(List.of(left.getRenderList(), right.getRenderList()));
    var state = new SodiumSceneView(null);

    assertSame(right, state.prepareLists(collector, LEFT_EYE).iterator(true).next().getRegion());
    int leftBefore = left.invalidations;
    int rightBefore = right.invalidations;
    assertSame(right, state.prepareLists(collector, SAME_SECTION).iterator(true).next().getRegion());
    assertEquals(leftBefore, left.invalidations);
    assertEquals(rightBefore, right.invalidations);

    assertSame(left, state.prepareLists(collector, RIGHT_EYE).iterator(true).next().getRegion());
    assertEquals(leftBefore + 1, left.invalidations);
    assertEquals(rightBefore + 1, right.invalidations);
  }

  @Test
  void preparedVisibilityPopulatesTheNativeCollectorAndFrame() {
    var region = new CountingRegion(0);
    var section = new RenderSection(region, 0, 4, 0);
    var traversedOnly = new RenderSection(region, 1, 4, 0);
    var state = new SodiumSceneView(null);
    state.markTraversed(section);
    state.markTraversed(traversedOnly);
    state.addVisible(section, 1 << RenderSectionFlags.HAS_BLOCK_GEOMETRY);
    state.addVisible(section, 1 << RenderSectionFlags.HAS_BLOCK_ENTITIES);

    var queue = TaskQueueType.ALWAYS_DEFER;
    var primary = new OcclusionSectionCollector(42, queue, queue);
    state.populatePrimary(primary, 42);

    assertEquals(42, section.getLastVisibleFrame());
    assertEquals(42, traversedOnly.getLastVisibleFrame());
    assertEquals(List.of(region.getRenderList()), primary.getUnsortedRenderLists());
    assertEquals(1, region.getRenderList().size());
    assertEquals(1, region.getRenderList().getSectionsWithGeometryCount());
    assertEquals(1, region.getRenderList().getSectionsWithEntitiesCount());
  }

  private static SectionCollector collector(boolean fallback) {
    var queue = TaskQueueType.ALWAYS_DEFER;
    return fallback ? new TreeSectionCollector(1, queue, queue, new Long2ReferenceOpenHashMap<>())
        : new OcclusionSectionCollector(1, queue, queue);
  }

  private static Viewport viewport(int x) {
    return new Viewport(null, new Vector3d(x, 72, 0));
  }

  private static final class CountingRegion extends RenderRegion {
    private int invalidations;

    CountingRegion(int x) {
      super(x, 1, 0, null);
    }

    @Override
    public void clearAllCachedBatches() {
      invalidations++;
    }
  }
}
