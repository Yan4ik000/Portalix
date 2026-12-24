package dev.portalix.gametest;

import com.sun.jna.Function;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.COM.Unknown;
import com.sun.jna.platform.win32.Guid.GUID;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import java.io.IOException;
import java.nio.file.Path;

/** Windows Media Foundation sink writer. All calls and COM objects belong to one encoder thread. */
final class Mp4Writer implements AutoCloseable {
  static final int WIDTH = 1824, HEIGHT = 1026, FPS = 30;
  static final int AUDIO_RATE = 48000, AUDIO_STRIDE = 4;
  static final long SECOND = 10_000_000L; // Media Foundation timestamps are in 100 ns units.

  // Attribute keys from mfapi.h, shared by input and output media types.
  private static final GUID MAJOR = new GUID("48eba18e-f8c9-4687-bf11-0a74c9f96a8f");
  private static final GUID SUBTYPE = new GUID("f7e34c9a-42e8-4714-b74b-cb29d72c35e5");
  private static final GUID SIZE = new GUID("1652c33d-d6b2-4012-b834-72030849a37d");
  private static final GUID RATE = new GUID("c459a2e8-3d2c-4e44-b132-fee5156c7bb0");
  private static final GUID ASPECT = new GUID("c6376a1e-8d0a-4027-be45-6d9a0ad39bb6");
  private static final GUID INTERLACE = new GUID("e2724bb8-e676-4806-b4b2-a8d6efb44ccd");
  private static final GUID BITRATE = new GUID("20332624-fb0d-4d9e-bd0d-cbf6786c102e");
  private static final GUID CHANNELS = new GUID("37e48bf5-645e-4c5b-89de-ada9e29b696a");
  private static final GUID AUDIO_HZ = new GUID("5faeeae7-0290-4c31-9e8a-c534f68d9dba");
  private static final GUID BYTES_PER_SECOND = new GUID("1aab75c8-cfef-451c-ab95-ac034b8e1731");
  private static final GUID ALIGNMENT = new GUID("322de230-9eeb-43bd-ab7a-ff412251541d");
  private static final GUID BITS = new GUID("f2deb57f-40fa-4764-aa33-ed4f2d1ff669");

  private final Com sink;
  private final int video, audio;

  @FunctionalInterface
  interface Recording {
    void write(Mp4Writer writer) throws IOException, InterruptedException;
  }

  static void encode(Path path, Recording recording) throws IOException, InterruptedException {
    check("CoInitializeEx", Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED).intValue());
    try {
      check("MFStartup", Function.getFunction("mfplat", "MFStartup").invokeInt(new Object[]{0x20070, 0}));
      try {
        var out = new PointerByReference();
        check("MFCreateSinkWriterFromURL", Function.getFunction("mfreadwrite", "MFCreateSinkWriterFromURL")
            .invokeInt(new Object[]{new WString(path.toAbsolutePath().toString()), null, null, out}));
        try (var sink = new Com(out); var writer = new Mp4Writer(sink)) {
          recording.write(writer);
        }
      } finally {
        Function.getFunction("mfplat", "MFShutdown").invokeInt(new Object[0]);
      }
    } finally {
      Ole32.INSTANCE.CoUninitialize();
    }
  }

  @Override public void close() {
    // Keep the playable part of a clip even if an assertion fails during recording.
    sink.call(11, "Finalize");
  }

  private Mp4Writer(Com sink) {
    this.sink = sink;
    try (var encoded = create("MFCreateMediaType"); var raw = create("MFCreateMediaType")) {
      encoded.type("73646976", "34363248"); // Video / H.264
      encoded.integer(BITRATE, 8_000_000);
      raw.type("73646976", "00000016"); // Video / RGB32
      for (var type : new Com[]{encoded, raw}) {
        type.pair(SIZE, WIDTH, HEIGHT);
        type.pair(RATE, FPS, 1);
        type.pair(ASPECT, 1, 1);
        type.integer(INTERLACE, 2); // progressive
      }
      video = stream(encoded, raw);
    }
    try (var encoded = create("MFCreateMediaType"); var raw = create("MFCreateMediaType")) {
      encoded.type("73647561", "00001610"); // Audio / AAC
      encoded.integer(BYTES_PER_SECOND, 24_000);
      raw.type("73647561", "00000001"); // Audio / PCM
      raw.integer(ALIGNMENT, AUDIO_STRIDE);
      raw.integer(BYTES_PER_SECOND, AUDIO_RATE * AUDIO_STRIDE);
      for (var type : new Com[]{encoded, raw}) {
        type.integer(CHANNELS, 2);
        type.integer(AUDIO_HZ, AUDIO_RATE);
        type.integer(BITS, 16);
      }
      audio = stream(encoded, raw);
    }
    sink.call(5, "BeginWriting");
  }

  private int stream(Com encoded, Com raw) {
    var index = new IntByReference();
    sink.call(3, "AddStream", encoded.getPointer(), index);
    sink.call(4, "SetInputMediaType", index.getValue(), raw.getPointer(), null);
    return index.getValue();
  }

  void picture(int[] pixels, long start, long end) {
    try (var buffer = create("MFCreateMemoryBuffer", pixels.length * 4)) {
      var data = new PointerByReference();
      buffer.call(3, "Lock", data, null, null);
      try {
        // RGB32 DIBs start at the bottom. The Minecraft screenshot starts at the top.
        var target = data.getValue();
        for (int y = 0; y < HEIGHT; y++)
          target.write((long) (HEIGHT - y - 1) * WIDTH * 4, pixels, y * WIDTH, WIDTH);
      } finally {
        buffer.call(4, "Unlock");
      }
      sample(video, buffer, pixels.length * 4, start, end);
    }
  }

  void sound(byte[] bytes, int length, long offset) {
    try (var buffer = create("MFCreateMemoryBuffer", length)) {
      var data = new PointerByReference();
      buffer.call(3, "Lock", data, null, null);
      try {
        data.getValue().write(0, bytes, 0, length);
      } finally {
        buffer.call(4, "Unlock");
      }
      sample(audio, buffer, length, offset * SECOND / AUDIO_RATE,
          (offset + length / AUDIO_STRIDE) * SECOND / AUDIO_RATE);
    }
  }

  private void sample(int stream, Com buffer, int length, long start, long end) {
    buffer.call(6, "SetCurrentLength", length);
    try (var sample = create("MFCreateSample")) {
      sample.call(42, "AddBuffer", buffer.getPointer());
      sample.call(36, "SetSampleTime", start);
      sample.call(38, "SetSampleDuration", end - start);
      sink.call(6, "WriteSample", stream, sample.getPointer());
    }
  }

  private static Com create(String function, Object... args) {
    var result = new PointerByReference();
    var parameters = java.util.Arrays.copyOf(args, args.length + 1);
    parameters[args.length] = result;
    check(function, Function.getFunction("mfplat", function).invokeInt(parameters));
    return new Com(result);
  }

  static void check(String call, int hr) {
    if (hr < 0) throw new IllegalStateException(call + " failed with HRESULT 0x" + Integer.toHexString(hr));
  }

  // JNA supplies IUnknown. The additional method slots follow mfobjects.h and mfreadwrite.h.
  static final class Com extends Unknown implements AutoCloseable {
    Com(PointerByReference ref) { super(ref.getValue()); }

    void call(int slot, String method, Object... args) {
      var parameters = new Object[args.length + 1];
      parameters[0] = getPointer();
      System.arraycopy(args, 0, parameters, 1, args.length);
      check(method, _invokeNativeInt(slot, parameters));
    }

    void type(String major, String subtype) {
      String suffix = "-0000-0010-8000-00aa00389b71";
      call(24, "SetGUID", MAJOR, new GUID(major + suffix));
      call(24, "SetGUID", SUBTYPE, new GUID(subtype + suffix));
    }

    void integer(GUID key, int value) { call(21, "SetUINT32", key, value); }

    void pair(GUID key, int high, int low) { call(22, "SetUINT64", key, (long) high << 32 | low); }

    @Override public void close() { Release(); }
  }
}
