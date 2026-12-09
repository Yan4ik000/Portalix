package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.portalix.client.compat.minecraft.SceneLightmapState;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightTexture.class)
abstract class PortalLightTextureMixin {
  @Shadow @Final private GameRenderer renderer;

  @Unique private SceneLightmapState.Inputs portalix$lightmapInputs;

  @Inject(method = "updateLightTexture", at = @At(value = "INVOKE", target =
      "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"),
      cancellable = true)
  private void portalix$skipUnchangedLightmap(
      float partialTick,
      CallbackInfo ci,
      @Local ProfilerFiller profiler,
      @Local int skyColor,
      @Local Vector3f ambientColor,
      @Local(ordinal = 1) float ambientLight,
      @Local(ordinal = 2) float skyFactor,
      @Local(ordinal = 4) float darknessBlend,
      @Local(ordinal = 5) float darkness,
      @Local(ordinal = 7) float nightVision,
      @Local(ordinal = 8) float blockFactor,
      @Local(ordinal = 9) float gamma,
      @Share("lightmapInputs") LocalRef<SceneLightmapState.Inputs> pending) {
    if (PortalSceneFrame.lightmap() != (Object) this) return;
    var inputs = new SceneLightmapState.Inputs(ambientLight, skyFactor, blockFactor, nightVision,
        darkness, renderer.getDarkenWorldAmount(partialTick), Math.max(0.0F, gamma - darknessBlend),
        skyColor, ambientColor.x, ambientColor.y, ambientColor.z);
    if (inputs.equals(portalix$lightmapInputs)) {
      profiler.pop();
      ci.cancel();
    } else {
      pending.set(inputs);
    }
  }

  @Inject(method = "updateLightTexture", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/MappableRingBuffer;rotate()V", shift = At.Shift.AFTER))
  private void portalix$commitLightmap(
      float partialTick,
      CallbackInfo ci,
      @Share("lightmapInputs") LocalRef<SceneLightmapState.Inputs> pending) {
    portalix$lightmapInputs = pending.get();
  }
}
