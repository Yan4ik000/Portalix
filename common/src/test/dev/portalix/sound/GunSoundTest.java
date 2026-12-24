package dev.portalix.sound;

import static dev.portalix.sound.SoundAttenuation.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.resource.ModAssetLoader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

class GunSoundTest {
  @Test void wetAndDryShotsSharePitchAndGainWhileCalibrationIsQuieter() {
    for (var normal : new GunSounds[]{GunSounds.FIRE_BLUE, GunSounds.FIRE_ORANGE}) {
      var wet = normal == GunSounds.FIRE_BLUE ? GunSounds.WET_FIRE_BLUE : GunSounds.WET_FIRE_ORANGE;
      var a = RandomSource.create(17);
      var b = RandomSource.create(17);
      assertTrue(wet.soundLevel() < normal.soundLevel(), "Underwater shots have a shorter range");
      for (int i = 0; i < 32; i++) {
        float pitch = normal.pitch(a);
        assertTrue(pitch >= .95 && pitch <= 1.05);
        assertEquals(pitch, wet.pitch(b));
        assertEquals(normal.volume(a), wet.volume(b));
      }
      assertTrue(GunSounds.DRYING_WARNING.volume(a) < normal.volume(a));
    }
  }

  @Test void distanceAndOcclusionAttenuatePositionalSounds() {
    int level = GunSounds.DRYING_WARNING.soundLevel();
    assertEquals(1, gain(0, 1000));
    assertTrue(gain(level, 0) > gain(level, 8));
    assertTrue(gain(level, 8) > gain(level, 20));
    assertTrue(gain(level, 20) < gain(GunSounds.FIRE_BLUE.soundLevel(), 20));
    assertEquals(.001f, gain(level, 820));
    assertEquals(0, occlusionRadius(0));
    assertTrue(occlusionRadius(level) > 0);
    assertEquals(1, occlusionGain(1));
    assertEquals(-2.7, 20 * Math.log10(occlusionGain(2)), 1e-8);
    assertEquals(-8.1, 20 * Math.log10(occlusionGain(4)), 1e-8);
  }

  @Test void introTailMatchesTheDurationOfOneCompleteLoop() throws IOException {
    long intro = samples(GunSounds.HOLD_INTRO);
    long loop = samples(GunSounds.HOLD);
    assertTrue(loop > 3 * 44100);
    assertEquals(192390, intro - loop, "The original WAV loop marker must survive export");
  }

  private static long samples(GunSounds sound) throws IOException {
    var event = ModAssetLoader.json("/assets/portalix/sounds.json").getAsJsonObject(sound.id());
    var file = event.getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString();
    try (var stream = ModAssetLoader.open("/assets/portalix/sounds/" + file.substring("portalix:".length()) + ".ogg")) {
      ByteBuffer ogg = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
      int firstPacket = 27 + Byte.toUnsignedInt(ogg.get(26));
      assertEquals(1, ogg.get(firstPacket + 11), "Positional sounds need mono audio");
      assertEquals(44100, ogg.getInt(firstPacket + 12));
      // The last Ogg page's granule position is the exact decoded PCM sample count.
      for (int page = 0; page < ogg.limit(); ) {
        assertEquals(0x5367674f, ogg.getInt(page));
        if ((ogg.get(page + 5) & 4) != 0) return ogg.getLong(page + 6);
        int segments = Byte.toUnsignedInt(ogg.get(page + 26));
        int size = 27 + segments;
        for (int i = 0; i < segments; i++) size += Byte.toUnsignedInt(ogg.get(page + 27 + i));
        page += size;
      }
      throw new AssertionError("Missing end-of-stream page in " + file);
    }
  }
}
