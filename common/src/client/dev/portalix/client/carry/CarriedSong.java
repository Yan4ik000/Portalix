package dev.portalix.client.carry;

import dev.portalix.compat.java.ScopedValue;
import dev.portalix.network.carry.CarrySongPayload;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.FloatSampleSource;
import net.minecraft.world.level.block.LevelEvent;

public final class CarriedSong implements FloatSampleSource {
  private static final ScopedValue<Long> ELAPSED = ScopedValue.newInstance();
  private final FloatSampleSource source;
  private final FloatArrayList tail = new FloatArrayList();

  public static void resume(ClientLevel level, CarrySongPayload song) {
    // Let vanilla own the sound, including the corresponding stop event and nearby listeners.
    ScopedValue.where(ELAPSED, song.elapsedTicks()).run(() ->
        level.levelEvent(LevelEvent.SOUND_PLAY_JUKEBOX_SONG, song.pos(), song.song()));
  }

  public static CompletableFuture<AudioStream> position(CompletableFuture<AudioStream> stream) {
    if (!ELAPSED.isBound()) return stream;
    long ticks = ELAPSED.get();
    if (ticks <= 0) return stream;
    // Vanilla opens the resource asynchronously. Never decode the prefix on the render or audio thread.
    return stream.thenApplyAsync(audio -> {
      if (!(audio instanceof FloatSampleSource source)) return audio;
      try {
        return new CarriedSong(source, ticks);
      } catch (IOException failure) {
        try {
          source.close();
        } catch (IOException close) {
          failure.addSuppressed(close);
        }
        throw new CompletionException(failure);
      }
    });
  }

  CarriedSong(FloatSampleSource source, long ticks) throws IOException {
    this.source = source;
    var format = source.getFormat();
    long frames = Math.round(ticks * (double) format.getSampleRate() / 20);
    // A Vorbis packet may straddle the resume point. Preserve its remaining interleaved samples.
    class Skip implements FloatConsumer {
      long remaining = frames * format.getChannels();

      @Override
      public void accept(float sample) {
        if (remaining > 0) remaining--;
        else tail.add(sample);
      }
    }
    var skip = new Skip();
    while (skip.remaining > 0) {
      if (!source.readChunk(skip)) break;
    }
  }

  @Override
  public AudioFormat getFormat() {
    return source.getFormat();
  }

  @Override
  public boolean readChunk(FloatConsumer output) throws IOException {
    if (tail.isEmpty()) return source.readChunk(output);
    tail.forEach(output);
    tail.clear();
    return true;
  }

  @Override
  public void close() throws IOException {
    source.close();
  }
}
