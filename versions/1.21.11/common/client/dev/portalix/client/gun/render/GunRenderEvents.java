package dev.portalix.client.gun.render;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.PortalCollector;
import dev.portalix.client.portal.PortalEffectWarmup;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.render.ParticleView;
import dev.portalix.gun.GunPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class GunRenderEvents {
  private GunRenderEvents() {}

  public static void register() {
    ClientPlatform.INSTANCE.registerRenderEvents();
  }

  public static void collect(SubmitNodeCollector collector, LevelRenderState state) {
    var camera = state.cameraRenderState;
    var sceneCamera = PortalSceneFrame.currentCameraState();
    var view = new ParticleView(
        camera.pos,
        new Vec3(camera.orientation.transform(new Vector3f(1, 0, 0))),
        new Vec3(camera.orientation.transform(new Vector3f(0, 1, 0))),
        sceneCamera != null && sceneCamera.cullFrustum != null
            ? sceneCamera.cullFrustum::isVisible : bounds -> true);
    if (PortalEffectWarmup.active()) {
      PortalEffectWarmup.submit(view, new ParticleCollector(collector.order(0)));
      return;
    }
    PortalixClient.portals().submit(view, new PortalCollector(collector));
    PortalixClient.shotEffects().submit(view, new ParticleCollector(collector.order(0)));
  }

  public static void renderCrosshair(GuiGraphics graphics) {
    Minecraft client = Minecraft.getInstance();
    if (GunPermissions.canUse(client.player)
        && (PortalixClient.input().reset.selecting()
            || PortalixClientSettings.get().showPortalCrosshair() && client.options.getCameraType().isFirstPerson())) {
      PortalGunHud.render(graphics);
    }
  }
}
