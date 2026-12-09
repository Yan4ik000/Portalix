package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class ClosingRefractionProbe implements AutoCloseable {
  private static ClosingRefractionProbe active;
  private CompletableFuture<Integer> pending;
  private CompletableFuture<Void> layers;
  private int sampledDraws;
  private int changedPixels;

  private ClosingRefractionProbe() {}

  static ClosingRefractionProbe arm() {
    check(active == null, "A closing refraction probe is already active");
    active = new ClosingRefractionProbe();
    return active;
  }

  public static void draw(RenderTarget target, Runnable draw, Supplier<CompletableFuture<Void>> verifyLayers) {
    var probe = active;
    if (probe == null || probe.pending != null || probe.changedPixels > 0
        || PortalSceneManager.isPortalView()) {
      draw.run();
      return;
    }
    if (probe.layers == null) probe.layers = verifyLayers.get();
    // Both copies bracket just the refraction draw in the same frame.
    var before = FrameCapture.readPixels(target);
    draw.run();
    probe.sampledDraws++;
    probe.pending = before.thenCombine(FrameCapture.readPixels(target), ClosingRefractionProbe::countChanges);
  }

  boolean complete() {
    if (pending != null && pending.isDone()) {
      changedPixels = pending.join();
      pending = null;
    }
    if (layers == null || !layers.isDone()) return false;
    layers.join();
    return changedPixels > 0;
  }

  String diagnostics() {
    return sampledDraws + " OIT draws sampled, pending=" + (pending != null)
        + ", changed RGB pixels=" + changedPixels + ", layer check=" + (layers != null && layers.isDone());
  }

  private static int countChanges(int[] before, int[] after) {
    int changed = 0;
    for (int i = 0; i < before.length; i++) {
      if (((before[i] ^ after[i]) & 0x00ffffff) != 0) changed++;
    }
    return changed;
  }

  @Override
  public void close() {
    if (active == this) active = null;
  }
}
