package dev.portalix.paper.mixin.world;

import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.server.PortalEntityTracking;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(ChunkMap.TrackedEntity.class)
abstract class PaperEntityTrackingMixin {
  @Shadow @Final private Entity entity;

  // The horizontal check may have passed through a different portal or the player's body.
  // Both limits must hold for the same observer.
  @Expression("? <= ?")
  @WrapOperation(method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
      at = @At(value = "MIXINEXTRAS:EXPRESSION", ordinal = 1),
      slice = @Slice(
          from = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;getEffectiveRange()I"),
          to = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z")),
      require = 1, allow = 1)
  private boolean portalix$verticalRange(double dySquared, double verticalRangeSquared, Operation<Boolean> original,
      ServerPlayer player, @Local(ordinal = 3) double horizontalSquared, @Local(ordinal = 4) double rangeSquared) {
    if (horizontalSquared <= rangeSquared && original.call(dySquared, verticalRangeSquared)) return true;
    return PortalEntityTracking.requiredOwner(entity, player)
        || PlayerPortalVisibility.of(player).eyeWithinRange(entity.position(), rangeSquared, verticalRangeSquared);
  }

  // Moonrise purges observers outside the new chunk without consulting updatePlayer.
  // A visible hook still needs its owner even if the owner's chunk isn't subscribed.
  @WrapOperation(method = "moonrise$tick", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;removePlayer(Lnet/minecraft/server/level/ServerPlayer;)V"),
      require = 1, allow = 1)
  private void portalix$keepHookOwner(ChunkMap.TrackedEntity tracker, ServerPlayer player, Operation<Void> original) {
    if (PortalEntityTracking.requiredOwner(entity, player)) tracker.updatePlayer(player);
    else original.call(tracker, player);
  }
}
