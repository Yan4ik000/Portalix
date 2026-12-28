package dev.portalix.client.portal.render;

import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.portal.traversal.PortalEntityCollisions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;

public final class PortalHandRenderer {
  private PortalHandRenderer() {}

  public static void render(PlayerRenderState player, Runnable draw) {
    var avatar = player.avatarRenderState;
    var client = Minecraft.getInstance();
    var entity = client.player;
    var view = PortalCameraController.currentView();
    if (avatar == null || entity == null || view == null
        || !PortalCameraController.active() && PortalEntityCollisions.intersectingPortal(entity) == null) {
      PortalClipping.without(draw);
      return;
    }

    // The avatar's light probe can be inside the wall while the camera sees the other side.
    var renderer = (EntityRendererAccessor) client.getEntityRenderDispatcher().getRenderer(entity);
    var probe = BlockPos.containing(view.position());
    int light = avatar.lightCoords;
    avatar.lightCoords = LightCoordsUtil.pack(
        renderer.portalix$blockLight(entity, probe), renderer.portalix$skyLight(entity, probe));
    try {
      PortalClipping.without(draw);
    } finally {
      avatar.lightCoords = light;
    }
  }
}
