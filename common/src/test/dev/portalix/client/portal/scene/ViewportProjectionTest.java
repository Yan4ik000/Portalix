package dev.portalix.client.portal.scene;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import java.util.Collections;
import java.util.Random;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class ViewportProjectionTest {
  @Test void growingViewsCanShareFrameGraphTargets() {
    var bounds = new PortalScreenVisibility.Bounds(-.3, -1, .3, 1);
    var view = PortalSceneViewport.of(bounds, 1919, 1079);
    assertEquals(view, view.retainSize(1, 1));
    var grown = view.retainSize(384, 1079);
    assertEquals(grown, view.retainSize(512, 1079));
    assertTrue(grown.width() >= view.width() && grown.width() < view.screenWidth());

    var close = PortalSceneViewport.of(
        new PortalScreenVisibility.Bounds(-.55, -1, .55, 1), 1919, 1079);
    assertEquals(close, close.retainSize(1, 1));
    var full = close.retainSize(grown.width(), grown.height());
    assertTrue(full.isFullScreen());
    assertEquals(grown, view.retainSize(full.width(), full.height()));
  }

  @Test void croppingAndNestedViewsPreservePixelCentersAtOddResolutions() {
    var random = new Random(Long.getLong("portalix.seed", 18241026L));
    for (int i = 0; i < 1500; i++) {
      int w = 320 + random.nextInt(3500), h = 200 + random.nextInt(1960);
      double x = random.nextDouble() * 2 - 1, y = random.nextDouble() * 2 - 1;
      var bounds = new PortalScreenVisibility.Bounds(x, y, x + (1 - x) * random.nextDouble(),
          y + (1 - y) * random.nextDouble());
      int depth = random.nextInt(1 + PortalViewLimits.MAX_RECURSION_DEPTH);
      var v = PortalSceneViewport.of(bounds, w, h, depth).retainSize(w / 2, h / 2);
      assertTrue(v.x() >= 0 && v.y() >= 0 && v.x() + v.width() <= w && v.y() + v.height() <= h);
      assertTrue(v.targetWidth() >= 1 && v.targetWidth() <= w);
      assertTrue(v.targetHeight() >= 1 && v.targetHeight() <= h);
      var parent = PortalSceneViewport.of(PortalScreenVisibility.SCREEN, w, h, Math.max(0, depth - 1));
      var transform = v.from(parent);
      var matrix = v.projection(new Matrix4f());
      for (double u : new double[]{bounds.left(), bounds.right()}) {
        for (double t : new double[]{bounds.top(), bounds.bottom()}) {
          var clip = matrix.transform(new Vector4f((float) u, (float) t, .3f, 1));
          double px = (u + 1) * w / 2, py = (t + 1) * h / 2;
          assertTrue(Math.abs(clip.x) <= 1.00001 && Math.abs(clip.y) <= 1.00001);
          assertEquals(px, v.x() + (clip.x + 1) * v.width() / 2, .001);
          assertEquals(py, v.y() + (clip.y + 1) * v.height() / 2, .001);
          assertEquals((px - v.x()) / v.width(), (px - parent.x()) / parent.width() * transform.x + transform.z, 1e-5);
          assertEquals((py - v.y()) / v.height(), (py - parent.y()) / parent.height() * transform.y + transform.w, 1e-5);
        }
      }
    }
  }

  @Test void recursiveViewsLowerResolutionWithoutFullScreenPromotion() {
    var bounds = new PortalScreenVisibility.Bounds(-1, -1, 1, 1);
    var d0 = PortalSceneViewport.of(bounds, 1920, 1080, 0);
    var d1 = PortalSceneViewport.of(bounds, 1920, 1080, 1);
    var d2 = PortalSceneViewport.of(bounds, 1920, 1080, 2);
    var d3 = PortalSceneViewport.of(bounds, 1920, 1080, 3);
    assertTrue(d0.isFullScreen());
    assertEquals(1920, d0.targetWidth());
    assertEquals(1080, d0.targetHeight());
    assertFalse(d1.isFullScreen());
    assertFalse(d2.isFullScreen());
    assertFalse(d3.isFullScreen());
    assertTrue(d0.targetWidth() > d1.targetWidth());
    assertTrue(d1.targetWidth() > d2.targetWidth());
    assertTrue(d2.targetWidth() > d3.targetWidth());
    assertTrue(d0.targetHeight() > d1.targetHeight());
    assertTrue(d1.targetHeight() > d2.targetHeight());
    assertTrue(d2.targetHeight() > d3.targetHeight());

    // Retaining against each view's own target size must stay stable across frames.
    assertEquals(d1, d1.retainSize(d1.targetWidth(), d1.targetHeight()));
    assertEquals(d2, d2.retainSize(d2.targetWidth(), d2.targetHeight()));
    assertEquals(d3, d3.retainSize(d3.targetWidth(), d3.targetHeight()));

    // Reusing a full-resolution target for a recursive view must still downscale it.
    var reused = d1.retainSize(d0.targetWidth(), d0.targetHeight());
    assertEquals(d1.targetWidth(), reused.targetWidth());
    assertEquals(d1.targetHeight(), reused.targetHeight());

    // Wide recursive views must not snap up to full screen height.
    var wide = PortalSceneViewport.of(new PortalScreenVisibility.Bounds(-1, -.6, 1, .6), 1920, 1080, 1);
    var wideRetained = wide.retainSize(wide.targetWidth(), wide.targetHeight());
    assertTrue(wideRetained.height() < 1080);
    assertTrue(wideRetained.targetWidth() < 1920);
  }

  @Test void interleavedSamplesFollowTheSameRayThroughNestedCrops() {
    var parent = PortalSceneViewport.of(new PortalScreenVisibility.Bounds(-.86, -.4, .9, .88), 1919, 1079, 1);
    var child = PortalSceneViewport.of(new PortalScreenVisibility.Bounds(-.16, -.26, .47, .39), 1919, 1079, 2);
    var outer = new PortalSceneSamples();
    var inner = new PortalSceneSamples();
    var projection = new Matrix4f().perspective(1.2f, 1.7f, .05f, 512);
    var rotation = new Matrix4f();
    var ray = new Vector4f(.31f, .18f, -3, 1);
    float last = 0;
    for (int i = 0; i < 5; i++) {
      var parentProjection = parent.projection(projection);
      var childProjection = child.projection(projection);
      assertEquals(i >= 2, outer.advance(parent, Vec3.ZERO, rotation, parentProjection, i > 0));
      assertEquals(i >= 3, inner.advance(child, Vec3.ZERO, rotation, childProjection, i > 1));
      var fromParent = parentProjection.transform(new Vector4f(ray));
      var fromChild = childProjection.transform(new Vector4f(ray));
      var uv = child.from(parent);
      inner.align(uv, outer);
      float x = .5f * (fromChild.x / fromChild.w + 1);
      assertEquals(x, .5f * (fromParent.x / fromParent.w + 1) * uv.x + uv.z, 1e-6);
      assertEquals(child.targetWidth(), inner.retainedWidth(inner.width()));
      if (i >= 2) assertTrue(inner.width() < child.targetWidth());
      if (i >= 3) assertEquals(.5f, Math.abs(x - last) * inner.width(), .001);
      last = x;
    }
  }

  @Test void depthAndSubpixelCameraChangesKeepAlignedColumns() {
    var window = PortalSceneViewport.of(PortalScreenVisibility.SCREEN, 1920, 1080, 1);
    for (boolean reverse : new boolean[] {false, true}) {
      var samples = new PortalSceneSamples();
      var rotation = new Matrix4f().rotateY(.7f);
      var eye = new Vec3(30_000, 120, -1000);
      for (int i = 0; i < 4; i++) {
        float far = 256 + i;
        var projection = new Matrix4f().perspective(1.2f, 1.77f, reverse ? far : .05f, reverse ? .05f : far, reverse);
        assertEquals(i >= 2, samples.advance(window, eye, rotation, projection, i > 0));
        assertNull(samples.reprojection());
        eye = eye.add(1e-7, 0, 0);
      }
      var moved = new Matrix4f().perspective(1.2f, 1.77f, reverse ? 260 : .05f, reverse ? .05f : 260, reverse);
      assertTrue(samples.advance(window, eye.add(.01, 0, 0), rotation, moved, true));
      assertNotNull(samples.reprojection());
      assertEquals(window.interleavedWidth(), samples.width());
    }
  }

  @Test void movingCropsProjectWorldPointsOntoThePreviousRaster() {
    for (boolean reverse : new boolean[] {false, true}) {
      var samples = new PortalSceneSamples();
      var origin = new Vec3(29_999_900, 70, -29_999_900);
      var lastEye = origin;
      var last = new Matrix4f();
      for (int i = 0; i < 6; i++) {
        var window = new PortalSceneViewport(480 + i * 7, 180 - i * 3, 960, 704, 1919, 1079, 1);
        var eye = origin.add(i * .037, i * .013, -i * .021);
        var view = new Matrix4f().rotateX(.004f * i).rotateY(-.007f * i);
        var projection = window.projection(new Matrix4f()
            .perspective(1.2f, 1.77f, reverse ? 512 : .05f, reverse ? .05f : 512, reverse));
        assertEquals(i >= 2, samples.advance(window, eye, view, projection, i > 0));
        var current = projection.mul(view);
        if (i >= 2) {
          var transform = samples.reprojection();
          assertNotNull(transform);
          for (double z : new double[] {-1.5, -12, -240}) {
            var point = origin.add(.17, -.08, z);
            var expected = last.transform(relative(point, lastEye));
            var actual = transform.transform(current.transform(relative(point, eye)));
            assertEquals(expected.x / expected.w, actual.x / actual.w, 1e-5);
            assertEquals(expected.y / expected.w, actual.y / actual.w, 1e-5);
            assertEquals(expected.z / expected.w, actual.z / actual.w, 1e-6);
          }
        }
        lastEye = eye;
        last = current;
      }
    }
  }

  private static Vector4f relative(Vec3 point, Vec3 eye) {
    var p = point.subtract(eye);
    return new Vector4f((float) p.x, (float) p.y, (float) p.z, 1);
  }

  @Test void cutsResizesAndGapsDiscardInterleavedColumns() {
    var samples = new PortalSceneSamples();
    var view = PortalSceneViewport.of(PortalScreenVisibility.SCREEN, 1920, 1080, 1);
    var rotation = new Matrix4f();
    var eye = Vec3.ZERO;
    var projection = new Matrix4f().perspective(1.2f, 1.77f, .05f, 512);
    assertFalse(samples.advance(view, eye, rotation, new Matrix4f(projection), false));
    assertFalse(samples.advance(view, eye, rotation, new Matrix4f(projection), true));
    assertTrue(samples.advance(view, eye, rotation, new Matrix4f(projection), true));
    rotation.rotateY((float) Math.PI);
    assertFalse(samples.advance(view, eye, rotation, new Matrix4f(projection), true));
    assertEquals(view.targetWidth(), samples.width());
    assertFalse(samples.advance(view, eye, rotation, new Matrix4f(projection), true));
    assertTrue(samples.advance(view, eye, rotation, new Matrix4f(projection), true));
    view = PortalSceneViewport.of(new PortalScreenVisibility.Bounds(-.3, -.5, .6, .7), 1920, 1080, 1);
    assertFalse(samples.advance(view, eye, rotation, view.projection(projection), true));
    assertEquals(view.targetWidth(), samples.width());
    assertFalse(samples.advance(view, eye, rotation, view.projection(projection), true));
    assertTrue(samples.advance(view, eye, rotation, view.projection(projection), true));
    assertFalse(samples.advance(view, eye, rotation, view.projection(projection), false));
    assertEquals(view.targetWidth(), samples.width());
    assertNull(samples.reprojection());
  }

  @Test void recursiveRadiusScalesDownWithoutExpandingOrFallingBelowMinimum() {
    assertEquals(12, PortalViewHorizon.recursiveRadius(12, 0));
    assertEquals(9, PortalViewHorizon.recursiveRadius(12, 1));
    assertEquals(8, PortalViewHorizon.recursiveRadius(12, 2));
    assertEquals(6, PortalViewHorizon.recursiveRadius(12, 3));
    assertEquals(2, PortalViewHorizon.recursiveRadius(4, 3));
    assertEquals(1, PortalViewHorizon.recursiveRadius(1, 2));
    assertEquals(5.5, PortalViewHorizon.recursiveFogRadius(5.5, 0));
    assertTrue(PortalViewHorizon.recursiveFogRadius(8.0, 2) <= 5.0);
    assertTrue(PortalViewHorizon.recursiveFogRadius(2.0, 3) <= 2.0);
    assertEquals(6.0, PortalViewHorizon.transitionRadius(6.0, 8.0, 0.0, 20.0), 1e-6);
    assertEquals(7.0, PortalViewHorizon.transitionRadius(6.0, 8.0, 10.0, 20.0), 1e-6);
    assertEquals(8.0, PortalViewHorizon.transitionRadius(6.0, 8.0, 40.0, 20.0), 1e-6);
    assertEquals(6.0, PortalViewHorizon.transitionRadius(8.0, 6.0, 20.0, 20.0), 1e-6);
    assertEquals(8.0, PortalViewHorizon.transitionRadius(6.0, 8.0, 0.0, 0.0), 1e-6);
  }

  @Test void recursiveFadeKeepsPaceWithTheCamera() {
    var up = new Vec3(0, 1, 0);
    var north = new Vec3(0, 0, -1);
    var floor = new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO, up, north, 1, 2);
    var ceiling = new PortalEndpoint(TestLevel.DIMENSION, up.scale(3), up.scale(-1), north, 1, 2);
    var link = PortalTopology.linkPair(new UUID(0, 1),
        new PortalInstance(floor, 0, 1, PortalGunVariant.STANDARD),
        new PortalInstance(ceiling, 0, 2, PortalGunVariant.STANDARD)).getFirst();
    for (int depth = 0; depth <= PortalViewLimits.MAX_RECURSION_DEPTH; depth++) {
      var surfaces = new PortalSurfaceTransitions();
      var limit = Collections.nCopies(depth + 1, link);
      var visible = limit.subList(1, limit.size());
      assertEquals(1, surfaces.unlinkedOpacity(limit, floor, false, depth, 0, 0, up));
      surfaces.changeCameraSpace(link);
      assertEquals(1, surfaces.unlinkedOpacity(visible, floor, true, depth, 1, 0, up.scale(3)));
      assertEquals(.75, surfaces.unlinkedOpacity(visible, floor, true, depth, 2, .25, up.scale(2.9)), 1e-6);
      assertEquals(.5, surfaces.unlinkedOpacity(visible, floor, true, depth, 3, .26, up.scale(2.25)), 1e-6);
      assertEquals(.5, surfaces.unlinkedOpacity(visible, floor, true, depth, 4, .27, up.scale(2.8)), 1e-6);
      assertEquals(0, surfaces.unlinkedOpacity(visible, floor, true, depth, 5, .28, up.scale(1.5)));
      assertEquals(1, surfaces.unlinkedOpacity(visible, floor, false, depth, 6, .29, up));
    }
  }

  @Test void tinyRecursivePortalsAreCulledWhilePrimaryStaysPlanned() {
    var up = new Vec3(0, 1, 0);
    var entrance = new PortalEndpoint(TestLevel.DIMENSION, new Vec3(0, 0, -2), new Vec3(0, 0, 1), up, 1, 2);
    var exit = new PortalEndpoint(TestLevel.DIMENSION, new Vec3(20, 0, 0), new Vec3(0, 0, 1), up, 1, 2);
    var links = PortalTopology.linkPair(new UUID(0, 0),
        new PortalInstance(entrance, 0, 1, PortalGunVariant.STANDARD),
        new PortalInstance(exit, 0, 2, PortalGunVariant.STANDARD));
    var projection = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9, .05f, 128);
    // Facing portals so the recursive portal is visible inside the primary view.
    var facing = PortalTopology.linkPair(new UUID(0, 1),
        new PortalInstance(
            new PortalEndpoint(TestLevel.DIMENSION, new Vec3(0, 0, -4), new Vec3(0, 0, 1), up, 1, 2),
            0, 1, PortalGunVariant.STANDARD),
        new PortalInstance(
            new PortalEndpoint(TestLevel.DIMENSION, new Vec3(0, 0, 4), new Vec3(0, 0, -1), up, 1, 2),
            0, 2, PortalGunVariant.STANDARD));

    var normal = PortalScenePlanner.plan(new PortalScreenVisibility(), TestLevel.DIMENSION, Vec3.ZERO,
        new Quaternionf(), projection, new Matrix4f(), (origin, range) -> facing, 128,
        portal -> true, 2, Vec3.ZERO, null, link -> 8, 1280, 720);
    assertTrue(normal.stream().anyMatch(v -> v.path().size() == 1));
    assertTrue(normal.stream().anyMatch(v -> v.path().size() >= 2));

    // At a 20x12 viewport, primary stays planned while tiny recursive views are culled.
    var tiny = PortalScenePlanner.plan(new PortalScreenVisibility(), TestLevel.DIMENSION, Vec3.ZERO,
        new Quaternionf(), projection, new Matrix4f(), (origin, range) -> facing, 128,
        portal -> true, 2, Vec3.ZERO, null, link -> 8, 20, 12);
    assertTrue(tiny.stream().anyMatch(v -> v.path().size() == 1));
    assertTrue(tiny.stream().noneMatch(v -> v.path().size() >= 2));

    // Unrelated pair stays planned at normal resolution too.
    var single = PortalScenePlanner.plan(new PortalScreenVisibility(), TestLevel.DIMENSION, Vec3.ZERO,
        new Quaternionf(), projection, new Matrix4f(), (origin, range) -> links, 128,
        portal -> true, 2, Vec3.ZERO, null, link -> 8, 1280, 720);
    assertTrue(single.stream().anyMatch(v -> v.path().size() == 1));
  }

  @Test void depthRangeMatchesBothGraphicsApisWithoutModifyingInput() {
    var original = new Matrix4f().perspective(1.2f, 16f / 9, .05f, 1024f);
    var copy = new Matrix4f(original);
    for (boolean zeroToOne : new boolean[] {false, true}) {
      var projection = PortalSceneViewport.cullingProjection(original, .25f, 800, zeroToOne);
      var near = projection.transform(new Vector4f(0, 0, -.25f, 1));
      var far = projection.transform(new Vector4f(0, 0, -800, 1));
      assertEquals(zeroToOne ? 0 : -1, near.z / near.w, 1e-5);
      assertEquals(1, far.z / far.w, 1e-5);
      assertEquals(copy, original);
    }
  }
}
