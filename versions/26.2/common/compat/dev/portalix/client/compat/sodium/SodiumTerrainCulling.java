package dev.portalix.client.compat.sodium;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class SodiumTerrainCulling {
  private SodiumTerrainCulling() {}

  public static boolean enabled(ClientLevel level, Camera camera, boolean terrainFlag) {
    if (SodiumRenderVersions.ASYNC_SECTION_MAP)
      return Minecraft.getInstance().smartCull && !(terrainFlag && level.getBlockState(camera.blockPosition()).isSolidRender());
    return terrainFlag;
  }
}
