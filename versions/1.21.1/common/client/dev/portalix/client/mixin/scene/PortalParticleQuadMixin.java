package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.particle.PortalParticleFrustum;
import net.minecraft.client.particle.SingleQuadParticle;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SingleQuadParticle.class)
abstract class PortalParticleQuadMixin {
  @Inject(method = "renderRotatedQuad(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lorg/joml/Quaternionf;FFFF)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/SingleQuadParticle;getU0()F"),
      cancellable = true)
  private void portalix$cullQuad(VertexConsumer output, Quaternionf rotation, float x, float y, float z,
      float partialTick, CallbackInfo ci, @Local(ordinal = 4) float size) {
    if (PortalParticleFrustum.outside(x, y, z, size, rotation)) ci.cancel();
  }
}
