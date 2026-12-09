package dev.portalix.neoforge.mixin;

import dev.portalix.client.portal.camera.CameraOrientationAccess;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Camera.class)
interface PortalCameraRollMixin extends CameraOrientationAccess.Roll {
  @Override
  @Invoker("setRotation")
  void portalix$setRotation(float yaw, float pitch, float roll);
}
