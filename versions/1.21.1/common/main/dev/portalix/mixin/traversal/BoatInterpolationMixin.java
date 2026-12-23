package dev.portalix.mixin.traversal;

import dev.portalix.compat.minecraft.EntityMovementAccess;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Boat.class)
abstract class BoatInterpolationMixin implements EntityMovementAccess.Interpolated {
  @Shadow private int lerpSteps;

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
  }
}
