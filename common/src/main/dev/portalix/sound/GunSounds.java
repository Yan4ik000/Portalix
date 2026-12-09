package dev.portalix.sound;

import dev.portalix.PortalixMod;
import dev.portalix.platform.RegistryPlatform;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

public enum GunSounds {
  PORTAL_OPEN_BLUE("portal_open_blue"),
  PORTAL_OPEN_ORANGE("portal_open_orange"),
  PORTAL_CLOSE_BLUE("portal_close_blue"),
  PORTAL_CLOSE_ORANGE("portal_close_orange"),
  PORTAL_FIZZLE("portal_fizzle"),
  PORTAL_AMBIENT("portal_ambient"),
  PORTAL_OPEN_LAYER("portal_open_layer"),
  INVALID_SURFACE("invalid_surface"),
  FIRE_BLUE("fire_blue"),
  FIRE_ORANGE("fire_orange"),
  DRYING_WARNING("drying_warning"),
  WET_FIRE_BLUE("wet_fire_blue"),
  WET_FIRE_ORANGE("wet_fire_orange"),
  WET_FIZZLE("wet_fizzle"),
  WET_RELEASE("wet_release"),
  WET_PORTAL_FIZZLE("wet_portal_fizzle"),
  INVALID("invalid"),
  DRAW("draw"),
  FIZZLE("fizzle"),
  HOLD("hold"),
  HOLD_INTRO("hold_intro"),
  RELEASE("release"),
  GRAB_FAILED("grab_failed"),
  PORTAL_ENTER("portal_enter"),
  PORTAL_EXIT("portal_exit");

  private final String id;
  private Supplier<SoundEvent> event;

  GunSounds(String id) {
    this.id = id;
  }

  public String id() {
    return this.id;
  }

  public SoundEvent sound() {
    return Objects.requireNonNull(this.event, "Unregistered gun sound " + this.id).get();
  }

  public static void register() {
    for (GunSounds sound : values()) {
      sound.event =
          RegistryPlatform.INSTANCE.register(
              Registries.SOUND_EVENT,
              PortalixMod.id(sound.id),
              () -> SoundEvent.createVariableRangeEvent(PortalixMod.id(sound.id)));
    }
  }

  public float volume(RandomSource random) {
    return SourceSoundSettings.volume(this, random);
  }

  public float pitch(RandomSource random) {
    return SourceSoundSettings.pitch(this, random);
  }

  public int soundLevel() {
    return SourceSoundSettings.soundLevel(this);
  }
}
