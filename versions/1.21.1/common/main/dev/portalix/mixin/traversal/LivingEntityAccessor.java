package dev.portalix.mixin.traversal;

import dev.portalix.compat.minecraft.EntityMovementAccess;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntity.class)
abstract class LivingEntityAccessor implements EntityMovementAccess.Interpolated {
  @Shadow protected int lerpSteps;
  @Shadow protected int lerpHeadSteps;

  @Override
  public int portalix$lerpSteps() {
    return lerpSteps;
  }

  @Override
  public void portalix$lerpSteps(int steps) {
    lerpSteps = steps;
  }

  @Override
  public void portalix$stopLerp() {
    lerpSteps = 0;
    lerpHeadSteps = 0;
  }
}
