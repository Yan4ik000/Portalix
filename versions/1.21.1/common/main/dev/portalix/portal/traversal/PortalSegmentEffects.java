package dev.portalix.portal.traversal;

import dev.portalix.compat.minecraft.SweptBlocks;
import dev.portalix.mixin.traversal.EntityCollisionAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// In 1.21.1 vanilla tests only the final box. A fast portal segment can cross an entire
// block (fire, cobweb, tripwire) before the entity reaches the plane in either world.
public final class PortalSegmentEffects {
  private record Contact(BlockPos pos, double distance) {}

  private PortalSegmentEffects() {}

  public static void apply(Entity entity, Vec3 movement) {
    if (movement.lengthSqr() == 0) return;
    var level = entity.level();
    var end = entity.getBoundingBox().deflate(1e-7);
    var start = end.move(movement.scale(-1));
    Vec3 from = start.getCenter(), to = end.getCenter();
    var contacts = new ArrayList<Contact>();
    SweptBlocks.visit(start, end, pos -> {
      var cell = new AABB(pos);
      if (end.intersects(cell) || !level.hasChunkAt(pos) || level.getBlockState(pos).isAir()) return;
      var expanded = cell.inflate(end.getXsize() * .5, end.getYsize() * .5, end.getZsize() * .5);
      var hit = expanded.clip(from, to);
      if (!start.intersects(cell) && hit.isEmpty()) return;
      contacts.add(new Contact(pos.immutable(), hit.map(from::distanceToSqr).orElse(0.0)));
    });
    contacts.sort(Comparator.comparingDouble(Contact::distance));
    for (var contact : contacts) {
      if (!entity.isAlive() || entity.level() != level) break;
      var block = level.getBlockState(contact.pos());
      block.entityInside(level, contact.pos(), entity);
      ((EntityCollisionAccessor) entity).portalix$onInsideBlock(block);
    }
  }
}
