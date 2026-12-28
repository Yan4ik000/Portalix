package dev.portalix.neoforge.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LevelExtractor.class, priority = 1100)
abstract class SodiumBlockEntityExtractionMixin {
  @Unique private static final ScopedValue<Operation<Void>> PORTALIX_EXTRACTION = ScopedValue.newInstance();

  // Sodium 0.9.2 injects into NeoForge's old overload. Keep the current call chain
  // inside it, including other mods' wrappers and the terrain-only view condition.
  @WrapOperation(method = "extract", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractVisibleBlockEntities(Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/state/level/LevelRenderState;)V"),
      order = 900, allow = 1)
  private void portalix$extractBlockEntities(LevelExtractor extractor, Camera camera, float partialTick,
      LevelRenderState state, Operation<Void> original) {
    ScopedValue.where(PORTALIX_EXTRACTION, original)
        .run(() -> extractVisibleBlockEntities(camera, partialTick, state, camera.getCullFrustum()));
  }

  private void extractVisibleBlockEntities(
      Camera camera, float partialTick, LevelRenderState state, Frustum frustum) {
    PORTALIX_EXTRACTION.get().call(this, camera, partialTick, state);
  }
}
