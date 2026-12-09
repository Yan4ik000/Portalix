package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.api.PortalEndpoint;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

final class PortalViewStability {
  private final String name;
  private final Path directory;
  private final FrameCapture.Material landmark;
  private final PortalEndpoint[] surfaces;
  private FrameCapture.Frame first;
  private FrameCapture.Region region;
  private boolean[] mask;
  private BufferedImage phases;
  private long lastFrame;
  private long lastTick;
  private int count;
  private int samplePixels;
  private double maxChanged;
  private double maxMean;
  private double minLandmark = 1;

  PortalViewStability(String name, Path directory, FrameCapture.Material landmark, PortalEndpoint... surfaces) {
    this.name = name;
    this.directory = directory;
    this.landmark = landmark;
    this.surfaces = surfaces;
  }

  void observe(FrameCapture.Frame frame) {
    if (first == null) {
      first = frame;
      region = PortalSceneAssertions.aperture(frame, surfaces[surfaces.length - 1], .05);
      mask = PortalSceneAssertions.coreMask(frame, region, surfaces);
      for (boolean included : mask) if (included) samplePixels++;
      check(samplePixels >= 30, "The repeated surface is too small to resolve in " + name);
      phases = new BufferedImage(region.width() * 4, region.height() * 4, BufferedImage.TYPE_INT_RGB);
    } else {
      check(frame.id() == lastFrame + 1, "Missing a presented frame of " + name);
      check(frame.cameraPosition().distanceToSqr(first.cameraPosition()) < .00001
              && Math.abs(frame.cameraPitch() - first.cameraPitch()) < .01
              && Math.abs(frame.cameraYaw() - first.cameraYaw()) < .01,
          "The camera moved during the stationary view sample");
    }

    var difference = frame.difference(first, region, 35, mask);
    maxChanged = Math.max(maxChanged, difference.changedFraction());
    maxMean = Math.max(maxMean, difference.meanChannelDifference());
    int matched = 0;
    for (int y = 0; y < region.height(); y++) for (int x = 0; x < region.width(); x++) {
      int pixel = frame.pixel(region.x() + x, region.y() + y);
      if (count < 16)
        phases.setRGB((count % 4) * region.width() + x, (count / 4) * region.height() + y, pixel);
      if (mask[y * region.width() + x] && landmark.test(pixel)) matched++;
    }
    minLandmark = Math.min(minLandmark, (double) matched / samplePixels);
    count++;
    lastFrame = frame.id();
    lastTick = frame.gameTick();
  }

  boolean sampled() {
    return count >= 32 && lastTick - first.gameTick() >= 20;
  }

  Map<String, Object> verify() {
    try {
      ImageIO.write(phases, "png", directory.resolve(name + "-first-16-frames.png").toFile());
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
    var report = new LinkedHashMap<String, Object>();
    report.put("case", name);
    report.put("presentedFrames", count);
    report.put("firstFrame", first.id());
    report.put("lastFrame", lastFrame);
    report.put("elapsedTicks", lastTick - first.gameTick());
    report.put("samplePixels", samplePixels);
    report.put("maxChangedFraction", maxChanged);
    report.put("maxMeanChannelDifference", maxMean);
    report.put("landmark", landmark.name());
    report.put("minimumLandmarkFraction", minLandmark);
    check(maxChanged < .30 && maxMean < 18 && minLandmark >= .02, "Stationary recursive portal lost its image: " + report);
    return report;
  }
}
