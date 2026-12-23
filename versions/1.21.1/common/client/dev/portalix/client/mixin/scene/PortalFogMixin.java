package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.portal.scene.PortalSceneCamera;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
abstract class PortalFogMixin {
  @Shadow private static int targetBiomeFog;
  @Shadow private static int previousBiomeFog;
  @Shadow private static long biomeChangedTime;

  @WrapMethod(method = "setupColor")
  private static void portalix$color(Camera camera, float partialTick, ClientLevel level, int distance,
      float darkening, Operation<Void> original) {
    int radius = (int) Math.ceil(PortalSceneManager.fogRadius(distance));
    if (!(camera instanceof PortalSceneCamera view)) {
      original.call(camera, partialTick, level, radius, darkening);
      return;
    }

    // A dry portal must not reset underwater color interpolation in a different view.
    var primary = portalix$waterFog();
    portalix$restoreWaterFog(view.waterFog);
    try {
      view.sampleEnvironment(() -> original.call(camera, partialTick, level, radius, darkening));
      view.waterFog = portalix$waterFog();
    } finally {
      portalix$restoreWaterFog(primary);
    }
  }

  @Unique
  private static PortalSceneCamera.WaterFog portalix$waterFog() {
    return new PortalSceneCamera.WaterFog(targetBiomeFog, previousBiomeFog, biomeChangedTime);
  }

  @Unique
  private static void portalix$restoreWaterFog(PortalSceneCamera.WaterFog fog) {
    targetBiomeFog = fog.target();
    previousBiomeFog = fog.previous();
    biomeChangedTime = fog.changedAt();
  }

  @ModifyExpressionValue(method = "setupFog", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/player/LocalPlayer;blockPosition()Lnet/minecraft/core/BlockPos;"))
  private static BlockPos portalix$waterBiome(BlockPos player, @Local(argsOnly = true) Camera camera) {
    if (camera instanceof PortalSceneCamera view) return BlockPos.containing(view.environmentPosition());
    return PortalSceneManager.adjustingTerrainDistance() ? camera.getBlockPosition() : player;
  }
}
