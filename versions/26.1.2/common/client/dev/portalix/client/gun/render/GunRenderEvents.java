package dev.portalix.client.gun.render;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.PortalCollector;
import dev.portalix.client.portal.PortalEffectWarmup;
import dev.portalix.client.render.ParticleView;
import dev.portalix.gun.GunPermissions;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class GunRenderEvents {
  private GunRenderEvents() {}

  public static void register() {
    ClientPlatform.INSTANCE.registerRenderEvents();
  }

  public static void collect(SubmitNodeCollector collector, LevelRenderState state) {
    var camera = state.cameraRenderState;
    var view = new ParticleView(
        camera.pos,
        new Vec3(camera.orientation.transform(new Vector3f(1, 0, 0))),
        new Vec3(camera.orientation.transform(new Vector3f(0, 1, 0))),
        camera.initialized ? camera.cullFrustum::isVisible : bounds -> true);
    if (PortalEffectWarmup.active()) {
      if (PortalEffectWarmup.primaryView() && !IrisShaders.shadowPass()) {
        // Populate the hotbar atlas off screen while the level is loading.
        var client = Minecraft.getInstance();
        var graphics = new GuiGraphicsExtractor(client, GuiAccess.renderState(client), 0, 0);
        graphics.fakeItem(ModItems.gun(PortalGunVariant.STANDARD).getDefaultInstance(), -16, -16);
      }
      PortalEffectWarmup.submit(view, new ParticleCollector(collector.order(0)));
      return;
    }
    PortalixClient.portals().submit(view, new PortalCollector(collector));
    PortalixClient.shotEffects().submit(view, new ParticleCollector(collector.order(0)));
  }

  public static void renderCrosshair(GuiGraphicsExtractor graphics) {
    Minecraft client = Minecraft.getInstance();
    if (GunPermissions.canUse(client.player)
        && (PortalixClient.input().reset.selecting()
            || PortalixClientSettings.get().showPortalCrosshair() && client.options.getCameraType().isFirstPerson())) {
      PortalGunHud.render(graphics);
    }
  }
}
