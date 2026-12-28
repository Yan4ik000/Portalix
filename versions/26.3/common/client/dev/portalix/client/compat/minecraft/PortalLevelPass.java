package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import dev.portalix.client.mixin.scene.SkyRendererAccessor;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

final class PortalLevelPass {
  private PortalLevelPass() {}

  static void render(LevelRenderer renderer, CrossFrameResourcePool resources, CameraRenderState state,
      FogRenderer fog, boolean outline) {
    renderer.render(resources, outline, state, fog.getBuffer(FogRenderer.FogMode.WORLD), state.fogData.color, true, true);
  }

  static void retargetSky(LevelRenderer renderer, RenderTarget target) {
    if (renderer.skyRenderer() != null)
      ((SkyRendererAccessor) renderer.skyRenderer()).portalix$target(target);
  }
}
