package dev.portalix.client.portal;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.client.gun.sound.PositionalGunSound;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.particle.PortalParticleEffect;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.audio.PortalAudioRouter;
import dev.portalix.client.portal.render.PortalMarker;
import dev.portalix.client.portal.render.PortalOpeningAnimation;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.render.ParticleView;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.sound.GunSounds;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class PortalVisual {
  private static final double AMBIENT_DISTANCE = 128;
  private final Minecraft client;
  final PortalEndpoint endpoint;
  final long identity;
  final boolean orange;
  private final PortalGunVariant variant;
  private final PortalMarker.Texture markerTexture;
  private final PortalOpeningAnimation animation;
  final PortalParticleEffect particles;
  private final AABB bounds;
  final List<BlockPos> footprint;
  private SoundInstance ambient;
  private double closed = -1;

  PortalVisual(Minecraft client, PortalInstance member, boolean orange, double born, double now) {
    this.client = client;
    endpoint = member.endpoint();
    identity = member.identity();
    this.orange = orange;
    variant = member.variant();
    markerTexture = PortalMarker.texture(variant, orange);
    animation = new PortalOpeningAnimation(born, false);
    particles = new PortalParticleEffect(endpoint, variant, orange, identity, born, now);

    bounds = new AABB(endpoint.center(), endpoint.center()).inflate(4);
    footprint = PortalSurface.placementFootprint(endpoint).blocks();
  }

  float apertureScale(double now) {
    return PortalOpeningAnimation.apertureScale(animation.openingProgress(now));
  }

  boolean coversView(double now) {
    return animation.coversView(now);
  }

  void finishLink(double now) {
    animation.finishLink(now);
  }

  void unlink(double now) {
    animation.link(false, now);
  }

  void close(double now) {
    closed = now;
    particles.close(now);
  }

  void stopAmbient() {
    if (ambient != null) {
      client.getSoundManager().stop(ambient);
      ambient = null;
    }
  }

  void tick(double now, boolean ready, Vec3 camera) {
    if (ready) animation.link(true, now);
    if (PortalixClientSettings.get().portalAmbientSound()
        && PortalAudioRouter.withinDistance(camera, endpoint.center(), AMBIENT_DISTANCE)) {
      if (ambient == null || !client.getSoundManager().isActive(ambient)) {
        ambient =
            new PositionalGunSound(
                client, GunSounds.PORTAL_AMBIENT, null, endpoint.center(), true);
        client.getSoundManager().play(ambient);
      }
    } else stopAmbient();
  }

  boolean visible(ParticleView view, ParticleCollector markers) {
    if (client.level == null || !endpoint.dimension().equals(client.level.dimension())
        || !view.frustum().test(bounds)) return false;
    if (markers != null) PortalMarker.submit(markers.target(), endpoint, markerTexture, view.position());
    return footprintLoaded();
  }

  void submit(double now, Vec3 camera, ParticleCollector surfaces) {
    var geometry = particles.geometry();
    if (closed >= 0 && geometry.isEmpty()) return;
    float open = animation.openingProgress(closed < 0 ? now : closed);
    if (closed < 0 && camera.subtract(endpoint.center()).dot(endpoint.normal()) > 0)
      ClientPlatform.INSTANCE.submit(surfaces.target(),
          Phase.SOLID,
          new PortalSurfaceRenderer.Submit(
              endpoint,
              orange,
              variant,
              open,
              animation.unlinkedOpacity(now),
              (float) (now % 1000),
              true,
              true,
              camera,
              List.of()));
    if (!geometry.isEmpty())
      ClientPlatform.INSTANCE.submit(surfaces.target(),
          Phase.AFTER_TERRAIN,
          new PortalSurfaceRenderer.Submit(
              endpoint,
              orange,
              variant,
              open,
              animation.unlinkedOpacity(now),
              (float) (now % 1000),
              false,
              closed < 0,
              camera,
              geometry));
  }

  private boolean footprintLoaded() {
    for (BlockPos pos : footprint) {
      if (!client.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return false;
    }
    return true;
  }
}
