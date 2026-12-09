package dev.portalix.client.compat.minecraft;

import dev.portalix.client.mixin.scene.GameRendererAccessor;
import dev.portalix.client.mixin.scene.LightTextureAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;

public final class SceneLightmapState {
  private SceneLightmapState() {}

  static void update(Minecraft client, LightTexture lightmap, float partialTick) {
    var primary = ((GameRendererAccessor) client.gameRenderer).portalix$primaryLightTexture();
    var state = (LightTextureAccessor) lightmap;
    state.portalix$flicker(((LightTextureAccessor) primary).portalix$flicker());
    state.portalix$needsUpdate(true);
    lightmap.updateLightTexture(partialTick);
  }

  public record Inputs(
      float ambientLight,
      float skyFactor,
      float blockFactor,
      float nightVision,
      float darkness,
      float worldDarkening,
      float brightness,
      int skyColor,
      float ambientRed,
      float ambientGreen,
      float ambientBlue) {}
}
