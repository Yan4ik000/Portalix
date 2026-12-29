package dev.portalix.client.portal.scene;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;

public abstract class PortalCameraAdapter extends Camera {
  public static final String PREPARE_CULLING = "Lnet/minecraft/client/Camera;prepareCullFrustum()V";
  public static final String CULLING_PROJECTION = "createCullFrustum";
  public static final String FOG_METHOD = "calculateFogType";

  abstract FogType sampleFogType();

  @Override
  public final FogType getFogType() {
    return sampleFogType();
  }

  final FogData setupFog(FogRenderer renderer, int distance, DeltaTracker delta, float darkening, ClientLevel level) {
    var primary = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
    return renderer.setupFog(this, distance, delta, darkening, level, primary.fogData.shouldCreateBossFog);
  }
}
