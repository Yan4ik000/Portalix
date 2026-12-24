package dev.portalix.gametest;

import com.sun.jna.platform.win32.Ole32;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Framebuffer and game audio share one clock. No waiting or encoding on the render thread. */
final class GameRecording implements AutoCloseable {
  private record Frame(long time, CompletableFuture<int[]> image) {}

  private final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(9);
  private final ArrayBlockingQueue<byte[]> audio = new ArrayBlockingQueue<>(512);
  private final CompletableFuture<Void> finished = new CompletableFuture<>();
  private final CompletableFuture<Void> audioFinished = new CompletableFuture<>();
  private final long start;
  private long next;
  private volatile boolean closed;

  GameRecording(Path directory, String name) {
    var ready = new CompletableFuture<Long>();
    boolean soundTest = directory.endsWith("audio") || name.equals("actions") || name.equals("immersion");
    Thread.ofPlatform().daemon().name("Portalix MP4").start(() -> {
      try {
        Mp4Writer.encode(directory.resolve(name + ".mp4"), writer -> {
          Thread.ofPlatform().daemon().name("Portalix game audio").start(() -> captureSound(ready));
          write(writer, soundTest);
        });
        finished.complete(null);
      } catch (Throwable failure) {
        ready.completeExceptionally(failure);
        finished.completeExceptionally(failure);
      }
    });
    try {
      start = ready.orTimeout(15, TimeUnit.SECONDS).join();
    } catch (RuntimeException e) {
      closeInput(0);
      throw e;
    }
  }

  private void captureSound(CompletableFuture<Long> ready) {
    try {
      Mp4Writer.check("CoInitializeEx", Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED).intValue());
      try (var source = new GameAudio()) {
        source.start();
        ready.complete(System.nanoTime());
        // WASAPI retains only a few packets. Drain them independently of GPU and codec stalls.
        while (!closed && !finished.isDone()) {
          source.awaitPacket();
          for (byte[] packet; (packet = source.read()) != null;) audio.add(packet);
        }
      } finally {
        Ole32.INSTANCE.CoUninitialize();
      }
      audioFinished.complete(null);
    } catch (Throwable failure) {
      ready.completeExceptionally(failure);
      audioFinished.completeExceptionally(failure);
    }
  }

  synchronized CompletableFuture<int[]> request(long now) {
    long elapsed = now - start;
    // Keep one slot for the end marker. A slow encoder must never stall the render thread.
    if (closed || finished.isDone() || elapsed < next || frames.remainingCapacity() <= 1) return null;
    long slot = elapsed * Mp4Writer.FPS / 1_000_000_000L;
    next = (slot + 1) * 1_000_000_000L / Mp4Writer.FPS;
    var image = new CompletableFuture<int[]>();
    frames.add(new Frame(elapsed / 100, image));
    return image;
  }

  private void write(Mp4Writer writer, boolean soundTest) throws IOException, InterruptedException {
    boolean visible = false, audible = false;
    long audioFrames = 0;
    long time = 0;
    Frame frame = frames.take();
    if (frame.image == null) throw new IOException("No rendered video frames");
    while (frame.image != null) {
      var nextFrame = frames.take();
      int[] pixels = frame.image.orTimeout(15, TimeUnit.SECONDS).join();
      if (!visible) {
        for (int i = 0; i < pixels.length; i += 127) {
          if ((pixels[i] & 0xffffff) != 0) {
            visible = true;
            break;
          }
        }
      }
      writer.picture(pixels, time, nextFrame.time);
      time = nextFrame.time;
      if (nextFrame.image == null || audioFinished.isCompletedExceptionally()) audioFinished.join();
      long target = time * Mp4Writer.AUDIO_RATE / Mp4Writer.SECOND;
      while (audioFrames < target) {
        var packet = audio.poll();
        if (packet == null) break;
        if (soundTest && !audible) {
          var samples = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN);
          while (samples.hasRemaining() && !audible) audible = Math.abs(samples.getShort()) > 8;
        }
        int bytes = packet.length;
        if (nextFrame.image == null) bytes = (int) Math.min(bytes, (target - audioFrames) * Mp4Writer.AUDIO_STRIDE);
        writer.sound(packet, bytes, audioFrames);
        audioFrames += bytes / Mp4Writer.AUDIO_STRIDE;
      }
      frame = nextFrame;
    }
    if (audioFrames == 0 || time - audioFrames * Mp4Writer.SECOND / Mp4Writer.AUDIO_RATE > Mp4Writer.SECOND / 10)
      throw new IOException("Game audio ended before the video");
    if (!visible) throw new IOException("Only black frames received from the game");
    if (soundTest && !audible) throw new IOException("Game audio was silent throughout the sound test");
  }

  private synchronized void closeInput(long end) {
    closed = true;
    frames.add(new Frame(end, null));
  }

  @Override public void close() {
    closeInput((System.nanoTime() - start) / 100);
    finished.orTimeout(30, TimeUnit.SECONDS).join();
  }
}
