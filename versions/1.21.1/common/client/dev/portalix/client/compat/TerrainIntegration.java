package dev.portalix.client.compat;

import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public interface TerrainIntegration {
  TerrainIntegration INSTANCE = OptionalRenderServices.load(TerrainIntegration.class, "sodium");

  void attach(LevelRenderer renderer, LevelRenderer owner);
  void release(LevelRenderer renderer);
  void restorePrimary();
  void exchangePrimary(@Nullable LevelRenderer renderer);
  BooleanSupplier meshCurrent(LevelRenderer renderer, BlockPos pos, boolean placing);
  boolean meshesReady(LevelRenderer renderer, PortalCameraRenderState camera);
  boolean primaryOccluderReady(PortalCameraRenderState camera, BlockPos wall);
  boolean primaryOccludes(PortalCameraRenderState camera, AABB bounds);
  void retarget(LevelRenderer renderer);
  void invalidateOcclusion(LevelRenderer renderer);

  static boolean usesOcclusionCulling(PortalCameraRenderState camera) {
    var client = Minecraft.getInstance();
    return usesOcclusionCulling(client.level, BlockPos.containing(camera.pos), client.player.isSpectator());
  }

  static boolean usesOcclusionCulling(ClientLevel level, BlockPos camera, boolean spectator) {
    return Minecraft.getInstance().smartCull && !(spectator && level.getBlockState(camera).isSolidRender(level, camera));
  }
}
