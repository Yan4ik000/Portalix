package dev.portalix.client.compat;

import dev.portalix.client.compat.sodium.SodiumRenderVersions;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public interface TerrainIntegration {
  TerrainIntegration INSTANCE = SodiumRenderVersions.SECTION_COLLECTORS
      ? OptionalRenderServices.require(SectionCollectors.class, "sodium")
      : OptionalRenderServices.load(TerrainIntegration.class, "sodium");

  interface SectionCollectors extends TerrainIntegration {
    boolean primaryOccluderReady(CameraRenderState camera, BlockPos wall);
  }

  void attach(LevelRenderer renderer, LevelRenderer owner);
  void release(LevelRenderer renderer);
  void restorePrimary();
  void exchangePrimary(LevelRenderer renderer);
  BooleanSupplier meshCurrent(LevelRenderer renderer, BlockPos pos, boolean placing);
  boolean meshesReady(LevelRenderer renderer, CameraRenderState camera);
  boolean primaryOccludes(CameraRenderState camera, AABB bounds);
  void retarget(LevelRenderer renderer);
  void invalidateOcclusion(LevelRenderer renderer);

  static boolean usesOcclusionCulling(CameraRenderState camera) {
    var client = Minecraft.getInstance();
    return usesOcclusionCulling(client.level, camera.blockPos, client.player.isSpectator());
  }

  static boolean usesOcclusionCulling(ClientLevel level, BlockPos camera, boolean spectator) {
    return Minecraft.getInstance().smartCull && !(spectator && level.getBlockState(camera).isSolidRender());
  }
}
