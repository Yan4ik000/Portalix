package dev.portalix.client.mixin.compat.asyncparticles;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.asyncparticles.AsyncParticlesApi;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.Map;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// AsyncParticles replaces render at priority 500. Draw its GPU queue through the
// regular per-particle path so billboards and culling use the portal's own camera.
@Mixin(ParticleEngine.class)
abstract class AsyncParticleExtractionMixin {
  @WrapOperation(method = {
      "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F)V",
      "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V"
  }, allow = 1, at = @At(value = "INVOKE",
      target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 0))
  private Object portalix$portalParticles(Map<?, ?> queues, Object type, Operation<Object> original) {
    var cpu = original.call(queues, type);
    return PortalSceneManager.isPortalView() ? AsyncParticlesApi.withGpuParticles(cpu, type) : cpu;
  }
}
