package dev.portalix.gametest.world.mixin;

import dev.portalix.gametest.world.CarryScene;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
abstract class SlimeParticles {
  @Inject(method = "createParticle", at = @At("RETURN"))
  private void slimeParticle(ParticleOptions options, double x, double y, double z,
                             double dx, double dy, double dz, CallbackInfoReturnable<Particle> result) {
    if (result.getReturnValue() == null) return;
    var type = options.getType();
    if (type == ParticleTypes.ITEM_SLIME || type == ParticleTypes.POOF)
      CarryScene.particle(type == ParticleTypes.POOF, x, y, z);
  }
}
