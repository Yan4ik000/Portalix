package dev.portalix.client.portal.terrain;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.TracingExecutor;
import net.minecraft.client.renderer.RenderBuffers;

public final class SharedTerrainExecutor {
  private static ExecutorService workers;
  private static TracingExecutor executor;

  private SharedTerrainExecutor() {}

  public static synchronized TracingExecutor executor(RenderBuffers buffers) {
    if (executor == null) {
      // The primary view and all exits share this pool. Leave CPU time for the render
      // thread and chunk generation when a newly linked view queues many sections.
      int parallelism =
          Math.max(1, Math.min(Runtime.getRuntime().availableProcessors() / 2,
              buffers.sectionBufferPool().getFreeBufferCount()));
      workers =
          Executors.newFixedThreadPool(
              parallelism,
              Thread.ofPlatform()
                  .name("Portal terrain-", 0)
                  .priority(Thread.NORM_PRIORITY)
                  .factory());
      executor = new TracingExecutor(workers);
    }
    return executor;
  }

  public static void close() {
    if (workers != null) workers.shutdown();
  }
}
