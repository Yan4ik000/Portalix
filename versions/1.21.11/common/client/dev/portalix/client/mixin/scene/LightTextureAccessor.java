package dev.portalix.client.mixin.scene;

import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightTexture.class)
public interface LightTextureAccessor {
  @Accessor("blockLightRedFlicker")
  float portalix$flicker();

  @Accessor("blockLightRedFlicker")
  void portalix$flicker(float flicker);

  @Accessor("updateLightTexture")
  void portalix$needsUpdate(boolean update);
}
