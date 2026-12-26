package dev.portalix.compat.minecraft;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SweptBlocks {
  private SweptBlocks() {}

  public static void visitNeighbors(AABB body, Vec3 movement, Consumer<BlockPos> visit) {
    var center = body.getCenter();
    BlockGetter.forEachBlockIntersectedBetween(
        center, center.add(movement), body.move(movement).inflate(1),
        (pos, iteration) -> {
          visit.accept(pos);
          return true;
        });
  }
}
