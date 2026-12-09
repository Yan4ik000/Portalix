package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.TerrainIntegration;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;

public final class SodiumTerrainCulling {
  private SodiumTerrainCulling() {}

  public static boolean enabled(ClientLevel level, Camera camera, boolean terrainFlag) {
    return TerrainIntegration.usesOcclusionCulling(level, camera.blockPosition(), terrainFlag);
  }
}
