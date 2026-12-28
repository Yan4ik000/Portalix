package dev.portalix.gametest.world.mixin;

import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.gametest.world.CarryScene;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortalBodyPose.class, remap = false)
abstract class CarryPoseSamples {
  @Inject(method = "rotation", at = @At("RETURN"))
  private static void orientation(Entity entity, float partial, Quaternionf cart, CallbackInfoReturnable<Quaternionf> result) {
    CarryScene.attitude(entity, partial, cart, result.getReturnValue());
  }
}
