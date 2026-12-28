package dev.portalix.client.mixin.carry;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BellBlockEntity.class)
abstract class CarriedBellMixin {
  // Only an actual ring at this position initializes the list. A bell that landed
  // mid-swing should finish the motion without starting a second raid detection.
  @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/level/block/entity/BellBlockEntity;areRaidersNearby"
          + "(Lnet/minecraft/core/BlockPos;Ljava/util/List;)Z"))
  private static boolean portalix$localRing(BlockPos pos, List<LivingEntity> entities, Operation<Boolean> original) {
    return entities != null && original.call(pos, entities);
  }
}
