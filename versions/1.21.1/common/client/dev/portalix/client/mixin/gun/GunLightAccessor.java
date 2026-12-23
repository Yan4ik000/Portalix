package dev.portalix.client.mixin.gun;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSystem.class)
public interface GunLightAccessor {
  @Accessor("shaderLightDirections")
  static Vector3f[] portalix$directions() {
    throw new AssertionError();
  }
}
