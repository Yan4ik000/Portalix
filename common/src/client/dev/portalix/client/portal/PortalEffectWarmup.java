package dev.portalix.client.portal;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.gun.render.GunHandRenderer;
import dev.portalix.client.particle.GunShotEffects;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.render.PortalMarker;
import dev.portalix.client.portal.render.PortalOpeningAnimation;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.ParticleView;
import dev.portalix.client.render.ParticleVisibility;
import dev.portalix.compat.java.ScopedValue;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import net.minecraft.client.Minecraft;

public final class PortalEffectWarmup {
  private record Preview(PortalEndpoint exit, boolean primaryView) {}

  private static final ScopedValue<Preview> VIEW = ScopedValue.newInstance();

  private PortalEffectWarmup() {}

  public static void render(PortalLink link, boolean primaryView, Runnable draw) {
    ScopedValue.where(VIEW, new Preview(link.exit().endpoint(), primaryView))
        .run(() -> PortalEntityScenes.renderPreview(link, draw));
  }

  public static boolean active() {
    return VIEW.isBound() && PortalSceneManager.isPortalView();
  }

  public static boolean primaryView() {
    return active() && VIEW.get().primaryView();
  }

  public static void submit(ParticleView view, ParticleCollector collector) {
    if (IrisShaders.shadowPass()) return;
    GunHandRenderer.warmup(collector);
    var exit = VIEW.get().exit();
    var forward = view.up().cross(view.right()).normalize();
    // The hidden camera looks straight through the exit. Keep the flash and the
    // opening beyond its clip plane, even if the camera is behind that plane.
    double distance = Math.max(0, exit.center().subtract(view.position()).dot(forward));
    var origin = view.position().add(forward.scale(distance));
    // A shot along the viewing axis collapses the projected trail to a point.
    var start = origin.add(forward.scale(.75)).add(view.right().scale(.12)).subtract(view.up().scale(.08));
    var end = origin.add(forward.scale(4));
    var endpoint = new PortalEndpoint(exit.dimension(), end, forward.scale(-1), view.up(), 1, 2);
    var variant = PortalGunVariant.STANDARD;
    var member = new PortalInstance(endpoint, 0, 1, variant);
    var client = Minecraft.getInstance();
    double now = PortalOpeningAnimation.OPEN_SECONDS * .75;
    var portal = new PortalVisual(client, member, false, 0, now);
    portal.particles.prepare(now, view.right(), view.up(), ParticleVisibility.stride(client));
    PortalMarker.submit(collector.target(), endpoint, PortalMarker.texture(variant, false), view.position());
    portal.submit(now, view.position(), collector);
    GunShotEffects.submitWarmup(view, collector, start, end);
  }
}
