package dev.portalix.client.mixin.compat.iris.nativebackend;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import dev.portalix.client.compat.iris.IrisViewHistory;
import net.irisshaders.iris.pathways.CenterDepthSampler;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CenterDepthSampler.class)
abstract class IrisCenterDepthMixin implements IrisViewHistory {
  @Shadow @Final private GpuTexture history;
  @Shadow private boolean hasFirstSample;
  @Shadow private int samples;

  @Override
  public void portalix$invalidateHistory() {
    RenderSystem.getDevice().createCommandEncoder().clearColorTexture(history, new Vector4f());
    hasFirstSample = false;
    samples = 0;
  }
}
