package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.portal.clip.PortalClipping;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LevelRenderer.class)
abstract class PortalSkyClipMixin {
  @WrapMethod(method = "renderSky")
  private void portalix$skyClip(Matrix4f view, Matrix4f projection, float partial, Camera camera,
      boolean foggy, Runnable fog, Operation<Void> original) {
    PortalClipping.without(() -> original.call(view, projection, partial, camera, foggy, fog));
  }
}
