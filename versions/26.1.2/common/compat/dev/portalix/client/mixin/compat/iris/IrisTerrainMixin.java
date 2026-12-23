package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.iris.IrisScene;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.irisshaders.iris.Iris;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LevelRenderer.class)
abstract class IrisTerrainMixin {
  @WrapMethod(method = "cullTerrain")
  private void portalix$sceneVisibility(Camera camera, Frustum frustum, boolean spectator, Operation<Void> original) {
    if (!PortalSceneManager.isPortalView() || !IrisShaders.active() || IrisShaders.shadowPass()) {
      original.call(camera, frustum, spectator);
      return;
    }
    // The portal pipeline is bound only for drawing. Its shadow pass saves
    // and restores the section lists prepared during extraction.
    if (IrisScene.current() != null) return;

    // Iris normally applies the pack's occlusion setting at renderLevel.
    var client = Minecraft.getInstance();
    boolean smartCull = client.smartCull;
    try {
      client.smartCull = smartCull && !Iris.getPipelineManager().getPipelineNullable().shouldDisableOcclusionCulling();
      original.call(camera, frustum, spectator);
    } finally {
      client.smartCull = smartCull;
    }
  }
}
