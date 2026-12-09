package dev.portalix.client.mixin.scene;

import dev.portalix.client.compat.minecraft.SceneFogAccess;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.portal.scene.PortalSceneCamera;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
abstract class PortalFogMixin implements SceneFogAccess {
  @Unique private FogData portalix$fog;

  @Inject(method = "setupFog", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/MappableRingBuffer;currentBuffer()Lcom/mojang/blaze3d/buffers/GpuBuffer;"))
  private void portalix$terrainFog(CallbackInfoReturnable<Vector4f> ci,
      @Local(argsOnly = true) Camera camera, @Local FogData fog) {
    var eye = camera.position();
    if (camera instanceof PortalSceneCamera view) {
      eye = view.portalix$state().pos;
      float airBeforeExit = (float) eye.distanceTo(camera.position());
      fog.environmentalStart += airBeforeExit;
      fog.environmentalEnd += airBeforeExit;
    }
    double radius = PortalSceneManager.fogRadius(Minecraft.getInstance().options.getEffectiveRenderDistance());
    PortalSceneManager.positionTerrainFog(fog, eye, radius);
    portalix$fog = fog;
  }

  @Override
  public FogData portalix$fogData() {
    return portalix$fog;
  }
}
