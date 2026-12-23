package dev.portalix.client.mixin.gun;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightTexture.class)
public interface GunLightTextureAccessor {
  @Accessor("lightTexture")
  DynamicTexture portalix$lightTexture();
}
