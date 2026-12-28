package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class SodiumProjectionMixin {
  @Dynamic("Sodium GameRendererStorage")
  @ModifyReturnValue(method = "sodium$getProjectionMatrix", at = @At("RETURN"), remap = false)
  private Matrix4fc portalix$projection(Matrix4fc original) {
    var camera = PortalSceneFrame.cameraState();
    return camera == null ? original : camera.projectionMatrix;
  }
}
