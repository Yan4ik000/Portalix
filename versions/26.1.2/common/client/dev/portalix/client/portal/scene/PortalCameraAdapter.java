package dev.portalix.client.portal.scene;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;

public abstract class PortalCameraAdapter extends Camera {
  public static final String PREPARE_CULLING =
      "Lnet/minecraft/client/Camera;createProjectionMatrixForCulling()Lorg/joml/Matrix4f;";
  public static final String CULLING_PROJECTION = "createProjectionMatrixForCulling";
  public static final String FOG_METHOD = "getFluidInCamera";

  abstract FogType sampleFogType();

  @Override
  public final FogType getFluidInCamera() {
    return sampleFogType();
  }

  final FogData setupFog(FogRenderer renderer, int distance, DeltaTracker delta, float darkening, ClientLevel level) {
    return renderer.setupFog(this, distance, delta, darkening, level);
  }
}
