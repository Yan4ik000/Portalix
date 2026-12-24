package dev.portalix.gametest;

import com.google.gson.Gson;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class FrameTimings implements AutoCloseable {
  private record Phase(String name, long time, long cpu, int frame, int gpuSample) {}
  private final ArrayList<Double> frameTimes = new ArrayList<>();
  private final ArrayList<Double> frameEnds = new ArrayList<>();
  private final ArrayList<Double> gpu = new ArrayList<>();
  private final ArrayList<Phase> phases = new ArrayList<>();
  private final Path info;
  private final long start, cpuStart;
  private final long epochMillis;
  private final com.sun.management.OperatingSystemMXBean os =
      (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
  private long lastFrame;
  private boolean closed;

  FrameTimings(Path directory, String name, boolean benchmark) {
    info = directory.resolve(name + ".frames.json");
    cpuStart = os.getProcessCpuTime();
    start = System.nanoTime();
    if (benchmark) lastFrame = start;
    epochMillis = System.currentTimeMillis();
  }

  synchronized void mark(String phase) {
    // The render thread can present a frame before the course names its first phase.
    phases.add(phases.isEmpty() ? new Phase(phase, start, cpuStart, 0, 0)
        : new Phase(phase, System.nanoTime(), os.getProcessCpuTime(), frameTimes.size(), gpu.size()));
  }

  synchronized void sample(long time, double gpuPercent) {
    if (closed || time <= lastFrame) return;
    if (gpuPercent > 0 && Double.isFinite(gpuPercent)) gpu.add(gpuPercent);
    if (lastFrame != 0) {
      frameTimes.add((time - lastFrame) / 1e6);
      frameEnds.add((time - start) / 1e6);
    }
    lastFrame = time;
  }

  @Override public void close() throws IOException {
    synchronized (this) {
      if (!phases.isEmpty()) mark(null);
      closed = true;
    }
    if (frameTimes.isEmpty()) throw new IOException("No frame timings: " + info);
    var data = new LinkedHashMap<String,Object>();
    long elapsed = System.nanoTime() - start;
    long cpuTime = os.getProcessCpuTime() - cpuStart;
    data.put("heapUsedBytes", ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
    data.putAll(summary(frameTimes, gpu));
    if (!phases.isEmpty()) {
      var breakdown = new LinkedHashMap<String,Object>();
      for (int i = 1; i < phases.size(); i++) {
        var a = phases.get(i - 1);
        var b = phases.get(i);
        // Charge the frame to the phase in which it finishes, including the placement frame.
        var metrics = summary(frameTimes.subList(a.frame, b.frame), gpu.subList(a.gpuSample, b.gpuSample));
        metrics.put("firstFrame", a.frame);
        metrics.put("cpuCoresUsed", (b.cpu - a.cpu) / (double) (b.time - a.time));
        metrics.put("startMs", (a.time - start) / 1e6);
        metrics.put("durationMs", (b.time - a.time) / 1e6);
        breakdown.put(a.name, metrics);
      }
      data.put("phases", breakdown);
    }
    data.put("seconds", elapsed / 1e9);
    data.put("cpuCoresUsed", cpuTime / (double) elapsed);
    data.put("frameTimesMs", frameTimes);
    data.put("startEpochMs", epochMillis);
    data.put("frameEndsMs", frameEnds);
    Files.writeString(info, new Gson().toJson(data));
  }

  private static Map<String,Object> summary(List<Double> frames, List<Double> gpu) {
    var metrics = new LinkedHashMap<String,Object>();
    var sorted = frames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
    metrics.put("frames", sorted.length);
    if (sorted.length > 0) {
      metrics.put("meanFps", 1000.0 * sorted.length / Arrays.stream(sorted).sum());
      metrics.put("medianMs", sorted[sorted.length / 2]);
      metrics.put("p95Ms", sorted[(int) (sorted.length * .95)]);
      metrics.put("p99Ms", sorted[(int) (sorted.length * .99)]);
      metrics.put("worstMs", sorted[sorted.length - 1]);
      metrics.put("over50ms", Arrays.stream(sorted).filter(ms -> ms > 50).count());
    }
    // Minecraft reports the GPU timer as a percentage of frame duration, not device-wide load.
    if (!gpu.isEmpty()) metrics.put("meanGpuFramePercent", gpu.stream().mapToDouble(Double::doubleValue).average().orElseThrow());
    return metrics;
  }
}
