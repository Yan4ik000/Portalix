package dev.portalix.client.portal.camera;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public interface CameraOrientationAccess {
  interface Roll {
    void portalix$setRotation(float yaw, float pitch, float roll);
  }

  void portalix$setPosition(Vec3 position);

  void portalix$setPose(Vec3 position, Quaternionf rotation);

  float portalix$takeEyeOffset(float partialTick);
}
