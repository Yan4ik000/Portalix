package dev.portalix.paper.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.query.PlayerPortalVisibility;
import io.papermc.paper.configuration.type.DespawnRange;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Mob.class)
abstract class PaperMobActivationMixin {
  @WrapOperation(method = "checkDespawn", at = @At(value = "INVOKE", target =
      "Lio/papermc/paper/configuration/type/DespawnRange;shouldDespawn(Lio/papermc/paper/configuration/type/DespawnRange$Shape;DDDD)Z"),
      require = 2, allow = 2)
  private boolean portalix$outsideAllViews(DespawnRange range, DespawnRange.Shape shape, double dxSquared,
      double dySquared, double dzSquared, double dy, Operation<Boolean> original) {
    if (!original.call(range, shape, dxSquared, dySquared, dzSquared, dy)) return false;
    var mob = (Mob) (Object) this;
    long key = ChunkPositions.pack(mob.chunkPosition());
    var position = mob.position();
    for (var player : mob.level().players()) {
      if (!(player instanceof ServerPlayer server) || !EntitySelector.PLAYER_AFFECTS_SPAWNING.test(player)) continue;
      var visibility = PlayerPortalVisibility.of(server);
      if (visibility.simulationChunks().contains(key)) return false;
      // Paper permits separate horizontal and vertical limits for each mob category.
      for (var eye : visibility.eyes()) {
        double x = eye.x - position.x;
        double y = Math.abs(eye.y - position.y);
        double z = eye.z - position.z;
        if (!original.call(range, shape, x * x, y * y, z * z, y)) return false;
      }
    }
    return true;
  }
}
