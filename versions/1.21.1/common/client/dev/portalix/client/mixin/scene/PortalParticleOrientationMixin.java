package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.particle.SingleQuadParticle;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SingleQuadParticle.class)
abstract class PortalParticleOrientationMixin {
  @Unique private Quaternionf portalix$rotation;

  // Sodium replaces vertex emission, but still orients the same particle for each camera.
  @WrapOperation(method = "render", at = @At(value = "NEW", target = "org/joml/Quaternionf", remap = false),
      require = 0)
  private Quaternionf portalix$orientation(Operation<Quaternionf> original) {
    if (!RenderSystem.isOnRenderThread() || !PortalSceneManager.hasParticleViews()) return original.call();
    if (portalix$rotation == null) portalix$rotation = original.call();
    return portalix$rotation.identity();
  }
}
