package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumPortalFrustum;
import dev.portalix.client.compat.sodium.SodiumTerrainIntegration;
import dev.portalix.client.portal.scene.PortalAtmosphere;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumTerrainTraversalMixin {
  // Hidden preparation skips renderLevel, so the global shader fog still belongs to another camera.
  @ModifyExpressionValue(method = "getEffectiveRenderDistance", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/systems/RenderSystem;getShaderFogEnd()F"))
  private float portalix$hiddenFog(float original) {
    return PortalSceneManager.preparingHiddenTerrain() && !IrisShaders.shadowPass()
        ? PortalAtmosphere.renderDistanceEnd(PortalSceneManager.camera().getPosition()) : original;
  }

  @ModifyReturnValue(method = "getSearchDistance", at = @At("RETURN"))
  private float portalix$distance(float original) {
    // The viewport already starts at the exit. Keep Sodium's own fog occlusion inside this window.
    if (IrisShaders.shadowPass() || !PortalSceneManager.limitedTerrain()) return original;
    return Math.min(original, PortalSceneManager.terrainRadius() * 16.0f);
  }

  // Traverse from the exit, but order translucent surfaces relative to the virtual eye.
  @Group(name = "portalix$sort", min = 1, max = 1)
  @ModifyArg(method = "createTerrainRenderList", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/lists/VisibleChunkCollector;createRenderLists(Lnet/caffeinemc/mods/sodium/client/render/viewport/Viewport;)Lnet/caffeinemc/mods/sodium/client/render/chunk/lists/SortedRenderLists;"),
      require = 0)
  private Viewport portalix$sortLegacy(Viewport viewport) {
    return SodiumPortalFrustum.drawViewport(viewport);
  }

  @Group(name = "portalix$sort", min = 1, max = 1)
  @ModifyVariable(method = "finalizeRenderLists", at = @At("HEAD"), argsOnly = true, require = 0)
  private Viewport portalix$sort(Viewport viewport) {
    return SodiumPortalFrustum.drawViewport(viewport);
  }

  @Inject(method = "onSectionAdded", at = @At("HEAD"))
  private void portalix$sectionAdded(int x, int y, int z, CallbackInfo callback) {
    SodiumTerrainIntegration.graphChanged(x, z);
  }

  @Inject(method = "update", at = @At("HEAD"))
  private void portalix$beginTraversal(CallbackInfo callback) {
    SodiumTerrainIntegration.beginTraversal();
  }

  @Inject(method = "update", at = @At("RETURN"))
  private void portalix$endTraversal(CallbackInfo callback) {
    SodiumTerrainIntegration.endTraversal();
  }
}
