package dev.portalix.client.mixin.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.irisshaders.iris.pipeline.FinalPassRenderer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FinalPassRenderer.class)
abstract class IrisColorTargetMixin {
  @Shadow private int lastColorTextureId;
  @Unique private RenderTarget portalix$colorOwner;

  @Inject(method = "<init>", at = @At("RETURN"))
  private void portalix$created(CallbackInfo ci) {
    portalix$colorOwner = Minecraft.getInstance().getMainRenderTarget();
  }

  @Inject(method = "renderFinalPass", at = @At("HEAD"))
  private void portalix$checkTarget(CallbackInfo ci) {
    var owner = Minecraft.getInstance().getMainRenderTarget();
    if (portalix$colorOwner == owner) return;
    portalix$colorOwner = owner;
    // Force Iris to attach the new color texture even if GL recycled its name.
    lastColorTextureId = -1;
  }
}
