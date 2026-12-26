package dev.portalix.compat.minecraft;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Candidate cells for a translated box. The consumer must copy any retained position. */
public final class SweptBlocks {
  private SweptBlocks() {}

  public static void visitNeighbors(AABB body, Vec3 movement, Consumer<BlockPos> visit) {
    var search = body.inflate(1 + 1e-7);
    visit(search, search.move(movement), visit);
  }

  public static void visit(AABB start, AABB end, Consumer<BlockPos> visit) {
    Vec3 movement = end.getCenter().subtract(start.getCenter());
    int pieces = Math.max(1, Mth.ceil(movement.length() / 4));
    var piece = start;
    for (int i = 1; i <= pieces; i++) {
      var next = i == pieces ? end : start.move(movement.scale((double) i / pieces));
      var swept = piece.minmax(next);
      var min = BlockPos.containing(swept.minX, swept.minY, swept.minZ);
      var max = BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ);
      for (var pos : BlockPos.betweenClosed(min, max)) {
        // Each coordinate moves monotonically. A cell shared with any earlier piece
        // was already visited at this piece's starting box, including exact edges.
        if (i > 1 && pos.getX() <= piece.maxX && pos.getX() + 1 > piece.minX
            && pos.getY() <= piece.maxY && pos.getY() + 1 > piece.minY
            && pos.getZ() <= piece.maxZ && pos.getZ() + 1 > piece.minZ) continue;
        visit.accept(pos);
      }
      piece = next;
    }
  }
}
