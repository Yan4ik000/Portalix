package dev.portalix.client.mixin.scene;

import dev.portalix.client.render.ParticleViewDistance;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Particle.class)
abstract class PortalParticleDistanceMixin implements ParticleViewDistance {
  @Shadow protected double x;
  @Shadow protected double y;
  @Shadow protected double z;

  @Unique private double portalix$viewDistanceSquared = Double.POSITIVE_INFINITY;

  @Override
  public boolean portalix$withinViewDistance(Vec3 observer) {
    return observer.distanceToSqr(x, y, z) <= portalix$viewDistanceSquared;
  }

  @Override
  public void portalix$viewDistanceSquared(double distance) {
    portalix$viewDistanceSquared = distance;
  }
}
