package dev.portalix.client.carry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import java.io.IOException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.FloatSampleSource;
import org.junit.jupiter.api.Test;

class CarriedSongTest {
  @Test void resumesBetweenPacketsWithoutLosingAChannelOrRepeatingThePrefix() throws IOException {
    // At 100 frames per second, one tick skips five stereo frames across two packets.
    var source = new FloatSampleSource() {
      private int sample;

      @Override
      public AudioFormat getFormat() {
        return new AudioFormat(100, 16, 2, true, false);
      }

      @Override
      public boolean readChunk(FloatConsumer output) {
        if (sample == 24) return false;
        for (int i = 0; i < 8; i++) output.accept((float) sample++);
        return true;
      }

      @Override
      public void close() {}
    };
    var samples = new FloatArrayList();
    try (var song = new CarriedSong(source, 1)) {
      assertTrue(song.readChunk(samples::add));
      assertEquals(6, samples.size());
      assertTrue(song.readChunk(samples::add));
      assertFalse(song.readChunk(samples::add));
    }
    assertEquals(14, samples.size());
    for (int i = 0; i < samples.size(); i++) assertEquals(10 + i, samples.getFloat(i));
  }
}
