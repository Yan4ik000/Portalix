package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.sodium.v08.SodiumViewCamera;
import dev.portalix.client.compat.sodium.v08.SodiumPrimaryView;
import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.mixin.compat.sodium.LevelRendererAccessor;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import net.minecraft.world.phys.AABB;

public final class SodiumTerrainIntegration implements TerrainIntegration {
  @Override
  public void attach(LevelRenderer renderer, LevelRenderer owner) {
    ((LevelRendererAccessor) renderer)
        .portalix$renderer(((LevelRendererExtension) owner).sodium$getWorldRenderer());
  }

  @Override
  public void restorePrimary() {
    ((SodiumPrimaryView) SodiumWorldRenderer.instance()).portalix$restorePrimary();
  }

  @Override
  public void exchangePrimary(LevelRenderer renderer) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$exchangePrimary(renderer);
  }

  @Override
  public boolean meshesReady(LevelRenderer renderer, PortalCameraRenderState camera) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    return world != null && ((SodiumPrimaryView) world).portalix$meshesReady(renderer, new SodiumViewCamera(camera.pos, camera.cullFrustum));
  }

  @Override
  public boolean primaryOccludes(PortalCameraRenderState camera, AABB bounds) {
    var world =
        ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getWorldRenderer();
    return world != null && ((SodiumPrimaryView) world).portalix$primaryOccludes(new SodiumViewCamera(camera.pos, camera.cullFrustum), bounds);
  }

  @Override
  public void release(LevelRenderer renderer) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$releaseView(renderer);
  }

  @Override
  public void retarget(LevelRenderer renderer) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$retargetView(renderer);
  }

  @Override
  public void invalidateOcclusion(LevelRenderer renderer) {
    var world = ((LevelRendererExtension) renderer).sodium$getWorldRenderer();
    if (world != null) ((SodiumPrimaryView) world).portalix$invalidateOcclusion();
  }
}
