package dev.portalix.gametest.movement;

import dev.portalix.portal.PortalLink;
import dev.portalix.gametest.Course;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** Samples both sides of the same link, independent of which camera is currently rendered. */
public final class HorizonTrace implements AutoCloseable {
  private static HorizonTrace active;
  private final Course c;
  private final int primary, preview;
  private final List<Pass> passes = new ArrayList<>();
  private PortalLink view;

  private record Sample(double tick, double local, double remote, String localGap, String remoteGap) {}
  private record Pass(long tick, List<Sample> frames) {
    Sample last() {
      return frames.getLast();
    }
  }

  HorizonTrace(Course course, int primary, int preview) {
    this.c = course;
    this.primary = primary;
    this.preview = preview;
    c.client(mc -> active = this);
  }

  public static void crossing(PortalLink link, long tick) {
    if (active == null) return;
    active.passes.add(new Pass(tick, new ArrayList<>()));
    active.view = link.inverse();
  }

  public static PortalLink view() {
    return active == null ? null : active.view;
  }

  public static void frame(double tick, double local, double remote) {
    if (active == null || active.view == null) return;
    var trace = active;
    var pass = trace.passes.getLast();
    var level = Minecraft.getInstance().level;
    int here = (int) trace.view.entrance().endpoint().center().x;
    int there = (int) trace.view.exit().endpoint().center().x;
    pass.frames.add(new Sample(tick - pass.tick, local, remote,
        TerrainDistance.missingLandmark(level, here, local),
        TerrainDistance.missingLandmark(level, there, remote)));
  }

  boolean settled(int index) {
    if (passes.size() <= index) return false;
    var pass = passes.get(index);
    return !pass.frames.isEmpty() && pass.last().tick >= 31
        && Math.abs(pass.last().local - primary) < .001 && Math.abs(pass.last().remote - preview) < .001;
  }

  boolean finishReturn() {
    if (!settled(1)) return false;
    // Freeze the frame we just checked. World time can resynchronize before close runs.
    active = null;
    return true;
  }

  boolean fading() {
    if (passes.isEmpty() || passes.getFirst().frames.isEmpty()) return false;
    var sample = passes.getFirst().last();
    return sample.tick > 30 && sample.remote > preview + .1 && sample.remote < primary - .1;
  }

  @Override public void close() {
    c.client(mc -> active = null);
  }

  void verify(String id, int turnaround) {
    c.check(passes.size() == 2, id + ": exactly two body crossings");
    var out = passes.getFirst();
    var back = passes.getLast();
    long elapsed = back.tick - out.tick;
    c.metric(id + "-returnTick", elapsed);
    c.check(!out.frames.isEmpty() && !back.frames.isEmpty(), id + ": captured frames on both legs");
    if (turnaround == 0) c.check(elapsed < 30, "Reversed during the 30 tick hold");
    if (turnaround == 1) {
      c.check(elapsed > 30 && out.last().remote > preview && out.last().remote < primary,
          "Reversed while departure fog was receding");
    }
    if (turnaround == 2) c.check(settled(0), "Reversed after redistribution completed");
    verifyPass(id + "-out", out, preview, primary);
    verifyPass(id + "-back", back, out.last().remote, out.last().local);
    c.check(settled(1), "Both radii converged after returning");
  }

  private void verifyPass(String id, Pass pass, double start, double other) {
    var first = pass.frames.getFirst();
    var last = pass.last();
    // The previous sample may have been taken up to one frame before the crossing.
    double tolerance = Math.max(.25, (primary - preview) / 12.0);
    c.metric(id, Map.of("frames", pass.frames.size(), "initial", List.of(first.local, first.remote),
        "final", List.of(last.local, last.remote), "endTick", last.tick));
    c.check(first.tick < 30 && Math.abs(first.local - start) < tolerance
        && Math.abs(first.remote - other) < tolerance, id + ": exchanged the current radii without resetting them");
    Sample previous = first;
    int intermediate = 0;
    for (var s : pass.frames) {
      if (!(s.local >= preview && s.local <= primary && s.remote >= preview && s.remote <= primary))
        throw new AssertionError(id + ": out of bounds " + s);
      if (s.tick < 30 && (Math.abs(s.local - first.local) > .001 || Math.abs(s.remote - first.remote) > .001))
        throw new AssertionError(id + ": radius changed during initial hold at " + s);
      // The client can resynchronize its world time between renders. Departure fog
      // follows that clock directly. Arrival fog accumulates only forward progress.
      double dt = s.tick - previous.tick;
      double step = Math.max(1, dt) * tolerance;
      double rewind = Math.max(0, -dt) * tolerance;
      if (s.local < previous.local - .001 || s.remote > previous.remote + rewind + .001
          || s.local - previous.local > step || previous.remote - s.remote > step)
        throw new AssertionError(id + ": discontinuous fog " + previous + " -> " + s);
      if (s.local > first.local + .01 && s.local < primary - .01) intermediate++;
      if (s.localGap != null || s.remoteGap != null)
        throw new AssertionError(id + ": missing landmark inside the local or portal radius at " + s);
      previous = s;
    }
    if (last.local - first.local > 1)
      c.check(intermediate > 0, id + ": the expanding horizon was gradual");
    c.check(last.tick >= 1, id + ": landmarks remained loaded on both sides and radii changed gradually");
  }
}
