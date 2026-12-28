package dev.portalix.client.gun.render;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.PortalCollector;
import dev.portalix.client.portal.PortalEffectWarmup;
import dev.portalix.client.render.ParticleView;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.gun.GunPermissions;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class GunRenderEvents {
  private GunRenderEvents() {}

  public static void register() {
    ClientPlatform.INSTANCE.registerRenderEvents();
  }

  public static PortalRenderQueue collect(Camera camera, Frustum frustum) {
    var collector = new PortalRenderQueue();
    var view = new ParticleView(
        camera.getPosition(),
        new Vec3(camera.rotation().transform(new Vector3f(1, 0, 0))),
        new Vec3(camera.rotation().transform(new Vector3f(0, 1, 0))),
        frustum == null ? bounds -> true : frustum::isVisible);
    if (PortalEffectWarmup.active()) {
      if (IrisShaders.shadowPass()) return collector;
      // Iris selects its extended vertex format only inside the world pass on 1.21.1.
      GunModels.view().warmupActiveShaders();
      GunModels.world().warmupActiveShaders();
      PortalEffectWarmup.submit(view, new ParticleCollector(collector));
      return collector;
    }
    PortalixClient.portals().submit(view, new PortalCollector(collector));
    PortalixClient.shotEffects().submit(view, new ParticleCollector(collector));
    return collector;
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
