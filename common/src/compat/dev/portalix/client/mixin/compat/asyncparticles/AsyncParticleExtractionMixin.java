package dev.portalix.client.mixin.compat.asyncparticles;

import com.google.common.collect.Iterators;
import dev.portalix.client.compat.asyncparticles.AsyncParticlesCompatibility;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.Iterator;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(QuadParticleGroup.class)
abstract class AsyncParticleExtractionMixin {
  @ModifyVariable(method = "extractRenderState", at = @At("STORE"), ordinal = 0)
  private Iterator<SingleQuadParticle> portalix$portalParticles(Iterator<SingleQuadParticle> particles) {
    if (!PortalSceneManager.isPortalView()) return particles;
    var gpuParticles = AsyncParticlesCompatibility.gpuParticles((QuadParticleGroup) (Object) this);
    if (gpuParticles == null || gpuParticles.isEmpty()) return particles;
    return Iterators.concat(particles, Iterators.filter(gpuParticles.iterator(), SingleQuadParticle::isAlive));
  }
}
