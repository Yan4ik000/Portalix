package dev.portalix.gametest.world.mixin;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockHandoff;
import dev.portalix.gametest.world.CarryBlockPixels;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CarriedBlockHandoff.class, remap = false)
abstract class CarryTurnSamples {
  @Inject(method = "turn", at = @At("RETURN"))
  private static void turn(CarriedBlock block, float partial, CallbackInfoReturnable<Matrix4f> result) {
    var probe = CarryBlockPixels.current();
    if (probe == null || block.parts() != 2) return;
    var pose = result.getReturnValue();
    double offset = pose == null ? 0 : Math.toDegrees(Math.atan2(pose.m20(), pose.m00()));
    probe.turn(block.turns() * 90 - offset, block.tickCount + (double) partial);
  }
}
