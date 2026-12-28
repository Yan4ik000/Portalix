package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.TerrainPipelineVisitor;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;

public final class SodiumTerrainIntegration implements SodiumTerrainMeshes {
  @Override
  public void restorePrimary() {
    ((SodiumPrimaryView) SodiumWorldRenderer.instance()).portalix$restorePrimary();
  }

  @Override
  public void exchangePrimary(LevelRenderer renderer) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$exchangePrimary(renderer);
    SodiumPortalIndices.retarget(renderer);
  }

  @Override
  public boolean meshesReady(LevelRenderer renderer, CameraRenderState camera) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    return world != null && ((SodiumPrimaryView) world).portalix$meshesReady(renderer, camera);
  }

  @Override
  public boolean primaryOccludes(CameraRenderState camera, AABB bounds) {
    var world =
        ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getWorldRenderer();
    return world != null && ((SodiumPrimaryView) world).portalix$primaryOccludes(camera, bounds);
  }

  @Override
  public void release(LevelRenderer renderer) {
    SodiumPortalIndices.close(renderer);
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$releaseView(renderer);
  }

  @Override
  public void retarget(LevelRenderer renderer) {
    SodiumPortalIndices.retarget(renderer);
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$retargetView(renderer);
  }

  @Override
  public void invalidateOcclusion(LevelRenderer renderer) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$invalidateOcclusion();
  }

  @Override
  public void visitTerrainPipelines(LevelRenderer renderer, TerrainPipelineVisitor visitor) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumTerrainPipelines) world).portalix$visitTerrainPipelines(visitor);
  }
}
