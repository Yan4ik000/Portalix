package dev.portalix.client.compat.sodium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;

final class ColumnSectionMapTest {
  @Test
  void publishingReusesNewColumnsAndPreservesUnchangedSectionsOfExistingColumns() {
    long old = SectionPos.asLong(4, -2, 8);
    long replaced = SectionPos.asLong(4, -1, 8);
    long added = SectionPos.asLong(4, -3, 8);
    long elsewhere = SectionPos.asLong(4, 0, 8);
    Object before = new Object();
    Object after = new Object();
    var published = new ColumnSectionMap<>();
    published.put(old, before);
    published.put(replaced, before);
    var pending = new ColumnSectionMap<>();
    pending.put(replaced, after);
    pending.put(added, null);
    pending.put(elsewhere, after);

    published.moveFrom(pending);

    assertEquals(4, published.size());
    assertSame(before, published.get(old));
    assertSame(after, published.get(replaced));
    assertTrue(published.containsKey(added));
    assertNull(published.get(added));
    assertSame(after, published.get(elsewhere));
    assertTrue(pending.isEmpty());
    assertFalse(pending.containsKey(elsewhere));

    pending.put(elsewhere, before);
    assertSame(after, published.get(elsewhere));
    assertEquals(3, published.removeColumn(old));
    assertEquals(1, published.size());
    assertSame(after, published.get(elsewhere));
  }
}
