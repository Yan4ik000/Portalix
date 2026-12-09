package dev.portalix.client.mixin.scene;

import dev.portalix.client.particle.PortalPickupParticle;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ItemPickupParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(targets = "net.minecraft.client.particle.ItemPickupParticleGroup$ParticleInstance")
abstract class PortalPickupRenderMixin {
  @ModifyArgs(method = "fromParticle", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/particle/ItemPickupParticleGroup$ParticleInstance;<init>(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;DDD)V"),
      require = 1, allow = 1)
  private static void portalix$sample(Args args, ItemPickupParticle particle, Camera camera, float partial) {
    if (particle instanceof PortalPickupParticle routed) {
      var offset = routed.position(partial).subtract(camera.position());
      args.set(1, offset.x);
      args.set(2, offset.y);
      args.set(3, offset.z);
    }
  }
}
