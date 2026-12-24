package dev.portalix.gametest;

import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Guid.GUID;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary.StdCallCallback;
import dev.portalix.gametest.Mp4Writer.Com;
import java.io.IOException;
import java.lang.ref.Reference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** WASAPI process loopback. Minecraft keeps its selected output device and normal playback. */
final class GameAudio implements AutoCloseable {
  private static final GUID AUDIO_CLIENT = new GUID("1cb9ad4c-dbfa-4c32-b178-c2f568a703b2");
  private static final GUID CAPTURE_CLIENT = new GUID("c8adbd64-e71e-48a0-a4de-185c395cd317");
  private static final int LOOPBACK = 0x20000, EVENT_CALLBACK = 0x40000, AUTO_CONVERT_PCM = 0x80000000;
  private final HANDLE event;
  private final Com client;
  private final Com capture;
  private final IntByReference count = new IntByReference(), flags = new IntByReference();
  private final PointerByReference data = new PointerByReference();

  GameAudio() throws InterruptedException {
    client = new Activation().open();
    try (var format = new Memory(18)) {
      // WAVEFORMATEX, interleaved stereo PCM, 16 bits per channel.
      format.clear();
      format.setShort(0, (short) 1);
      format.setShort(2, (short) 2);
      format.setInt(4, Mp4Writer.AUDIO_RATE);
      format.setInt(8, Mp4Writer.AUDIO_RATE * Mp4Writer.AUDIO_STRIDE);
      format.setShort(12, (short) Mp4Writer.AUDIO_STRIDE);
      format.setShort(14, (short) 16);
      client.call(3, "IAudioClient.Initialize", 0, LOOPBACK | AUTO_CONVERT_PCM | EVENT_CALLBACK, 20_000_000L, 0L, format, null);
      var output = new PointerByReference();
      client.call(14, "GetService", CAPTURE_CLIENT, output);
      capture = new Com(output);
    } catch (RuntimeException e) {
      client.close();
      throw e;
    }
    event = Kernel32.INSTANCE.CreateEvent(null, false, false, null);
  }

  void start() {
    client.call(13, "SetEventHandle", event);
    client.call(10, "IAudioClient.Start");
  }

  void awaitPacket() throws IOException {
    if (Kernel32.INSTANCE.WaitForSingleObject(event, 1000) != 0)
      throw new IOException("No audio event from the test process");
  }

  byte[] read() {
    capture.call(5, "GetNextPacketSize", count);
    if (count.getValue() == 0) return null;
    capture.call(3, "GetBuffer", data, count, flags, null, null);
    try {
      int length = count.getValue() * Mp4Writer.AUDIO_STRIDE;
      // AUDCLNT_BUFFERFLAGS_SILENT can be returned with a null data pointer.
      return (flags.getValue() & 2) != 0 ? new byte[length] : data.getValue().getByteArray(0, length);
    } finally {
      capture.call(4, "ReleaseBuffer", count.getValue());
    }
  }

  @Override public void close() {
    try (client; capture) {
      client.call(11, "IAudioClient.Stop");
    } finally {
      Kernel32.INSTANCE.CloseHandle(event);
    }
  }

  /** IActivateAudioInterfaceCompletionHandler. Keep its native callbacks alive through completion. */
  private static final class Activation {
    private static final GUID UNKNOWN = new GUID("00000000-0000-0000-c000-000000000046");
    private static final GUID AGILE = new GUID("94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90");
    private static final GUID HANDLER = new GUID("41d949ab-9862-444a-80f6-c261334da5eb");
    private interface Query extends StdCallCallback { int call(Pointer self, Pointer id, Pointer result); }
    private interface Ref extends StdCallCallback { int call(Pointer self); }
    private interface Complete extends StdCallCallback { int call(Pointer self, Pointer operation); }

    private final CountDownLatch released = new CountDownLatch(1);
    private final CountDownLatch ready = new CountDownLatch(1);
    private final AtomicInteger refs = new AtomicInteger(1);
    private final Callback[] callbacks = {
        (Query) (self, id, result) -> {
          GUID guid = new GUID(id);
          if (!guid.equals(UNKNOWN) && !guid.equals(HANDLER) && !guid.equals(AGILE)) {
            result.setPointer(0, null);
            return 0x80004002;
          }
          result.setPointer(0, self);
          refs.incrementAndGet();
          return 0;
        },
        (Ref) self -> refs.incrementAndGet(),
        (Ref) self -> {
          int remaining = refs.decrementAndGet();
          if (remaining == 1) released.countDown();
          return remaining;
        },
        (Complete) (self, operation) -> { ready.countDown(); return 0; }
    };

    Com open() throws InterruptedException {
      try (var table = new Memory((long) Native.POINTER_SIZE * callbacks.length);
           var handler = new Memory(Native.POINTER_SIZE);
           var params = new Memory(12);
           var variant = new Memory(24)) {
        for (int i = 0; i < callbacks.length; i++)
          table.setPointer((long) i * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(callbacks[i]));
        handler.setPointer(0, table);
        // AUDIOCLIENT_ACTIVATION_PARAMS inside a VT_BLOB. Include only this game process tree.
        params.setInt(0, 1);
        params.setInt(4, (int) ProcessHandle.current().pid());
        params.setInt(8, 0);
        variant.clear();
        variant.setShort(0, (short) 65);
        variant.setInt(8, 12);
        variant.setPointer(Native.POINTER_SIZE == 8 ? 16 : 12, params);
        var operation = new PointerByReference();
        Mp4Writer.check("ActivateAudioInterfaceAsync", Function.getFunction("Mmdevapi", "ActivateAudioInterfaceAsync")
            .invokeInt(new Object[]{new WString("VAD\\Process_Loopback"), AUDIO_CLIENT, variant, handler, operation}));
        try (var pending = new Com(operation)) {
          ready.await();
          var status = new IntByReference();
          var result = new PointerByReference();
          pending.call(3, "GetActivateResult", status, result);
          Mp4Writer.check("Activate game audio", status.getValue());
          return new Com(result);
        } finally {
          if (refs.get() != 1) released.await();
        }
      } finally {
        Reference.reachabilityFence(this);
      }
    }
  }
}
