package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.scene.PortalViewHorizon;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class PortalFogMixin {
  @WrapOperation(method = "extractCamera", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/fog/FogRenderer;setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;Z)Lnet/minecraft/client/renderer/fog/FogData;"))
  private FogData portalix$cameraFog(FogRenderer renderer, Camera camera, int distance, DeltaTracker delta,
      float darkening, ClientLevel level, boolean bossFog, Operation<FogData> original) {
    PortalViewHorizon.beginFrame(delta);
    double radius = PortalSceneManager.fogRadius(distance);
    var fog = original.call(renderer, camera, (int) Math.ceil(radius), delta, darkening, level, bossFog);
    PortalSceneManager.positionTerrainFog(fog, camera.position(), radius);
    return fog;
  }
}
