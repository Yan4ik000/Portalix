package dev.portalix.gametest.world.mixin;

import dev.portalix.client.carry.ClientCarryController;
import dev.portalix.gametest.world.CarryScene;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ClientCarryController.class, remap = false)
abstract class CarrySamples {
  @Inject(method = "renderCenter", at = @At("RETURN"))
  private void carryPosition(Entity entity, float partial, CallbackInfoReturnable<Vec3> result) {
    CarryScene.rendered(entity, partial, result.getReturnValue());
  }
}
