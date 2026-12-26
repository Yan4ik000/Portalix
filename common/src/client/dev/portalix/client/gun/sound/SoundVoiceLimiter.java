package dev.portalix.client.gun.sound;

import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftEntityMotion;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.camera.PortalCameraEnvironment;
import dev.portalix.sound.GunSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class SoundVoiceLimiter {
  private record Voice(
      GunSounds event, PositionalGunSound sound, Entity emitter, Vec3 position, double started) {
    boolean sameEmitter(Entity other, Vec3 origin) {
      return emitter == other && (emitter != null || position.equals(origin));
    }
  }

  private final Minecraft client;
  private final List<Voice> voices = new ArrayList<>();

  public SoundVoiceLimiter(Minecraft client) {
    this.client = client;
  }

  public PositionalGunSound play(GunSounds event, Entity emitter, Vec3 position) {
    if (client.level == null) return null;
    event = forListener(event);
    double now = (client.level.getGameTime() + (double) MinecraftEntityMotion.partial(client)) / 20.0;
    tick();
    if (event == GunSounds.PORTAL_OPEN_BLUE
        || event == GunSounds.PORTAL_OPEN_ORANGE
        || event == GunSounds.INVALID_SURFACE) {
      for (Voice voice : voices) {
        if (voice.event == event
            && voice.sameEmitter(emitter, position)
            && now - voice.started < .1) return null;
      }
    }
    GunSounds group = group(event);
    if (group != null) {
      var matching =
          voices.stream()
              .filter(voice -> group(voice.event) == group && voice.sameEmitter(emitter, position))
              .toList();
      for (int i = 0; i < matching.size() - 1; i++) {
        Voice old = matching.get(i);
        client.getSoundManager().stop(old.sound);
        voices.remove(old);
      }
    }
    PositionalGunSound sound =
        new PositionalGunSound(client, event, emitter, position, false);
    voices.add(new Voice(event, sound, emitter, position, now));
    client.getSoundManager().play(sound);
    return sound;
  }

  private GunSounds forListener(GunSounds sound) {
    var submerged = switch (sound) {
      case FIRE_BLUE -> GunSounds.WET_FIRE_BLUE;
      case FIRE_ORANGE -> GunSounds.WET_FIRE_ORANGE;
      case FIZZLE -> GunSounds.WET_FIZZLE;
      case RELEASE -> GunSounds.WET_RELEASE;
      case PORTAL_FIZZLE -> GunSounds.WET_PORTAL_FIZZLE;
      default -> null;
    };
    if (submerged == null) return sound;
    var camera = MinecraftRenderAccess.camera(client);
    return camera.isInitialized()
        && PortalCameraEnvironment.inFluidAt(client.level, MinecraftCamera.position(camera), FluidTags.WATER)
        ? submerged : sound;
  }

  private static GunSounds group(GunSounds event) {
    return switch (event) {
      case FIRE_BLUE, FIRE_ORANGE, WET_FIRE_BLUE, WET_FIRE_ORANGE -> GunSounds.FIRE_BLUE;
      case PORTAL_OPEN_BLUE, PORTAL_OPEN_ORANGE -> GunSounds.PORTAL_OPEN_BLUE;
      case PORTAL_OPEN_LAYER, INVALID_SURFACE -> event;
      default -> null;
    };
  }

  public void stopEmitter(int id) {
    voices.removeIf(
        voice -> {
          if (voice.emitter == null || voice.emitter.getId() != id) return false;
          if (group(voice.event) != GunSounds.FIRE_BLUE
              && voice.event != GunSounds.DRAW) return false;
          client.getSoundManager().stop(voice.sound);
          return true;
        });
  }

  public void tick() {
    voices.removeIf(voice -> !client.getSoundManager().isActive(voice.sound));
  }

  public void clear() {
    for (Voice voice : voices) client.getSoundManager().stop(voice.sound);
    voices.clear();
  }
}
