package dev.portalix.client.portal.scene;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.client.portal.render.PortalOpeningAnimation;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

class PortalScreenVisibilityTest {
  @Test void nestedViewsMustIntersectEveryOpeningAlongTheRoute() {
    var first = link(1, new Vec3(0, 0, -2));
    var middle = link(2, new Vec3(100.55, 1.1, -2));
    // Both destinations overlap the middle opening and the first opening's
    // bounding box. Only the nearer one to the optical axis fits both ellipses.
    var corner = link(3, new Vec3(203.65, 7.3, -16));
    var visible = link(4, new Vec3(202.85, 5.7, -16));
    for (int y : new int[] {1, -1}) {
      var projection = new Matrix4f().perspective((float) (Math.PI / 2), 1, .05f, 128).scale(1, y, 1);
      var views = PortalScenePlanner.plan(new PortalScreenVisibility(), TestLevel.DIMENSION, Vec3.ZERO,
          new Quaternionf(), projection, new Matrix4f(), (origin, range) -> {
            if (origin.x < 50) return List.of(first);
            if (origin.x < 150) return List.of(middle);
            return List.of(corner, visible);
          }, 128, portal -> true, 2, Vec3.ZERO, null, link -> 8, 1920, 1920);
      assertEquals(List.of(List.of(first, middle, visible), List.of(first, middle), List.of(first)),
          views.stream().map(PortalScenePlanner.View::path).toList());
    }
  }

  @Test void replacementShadersCanSampleOutsideTheEllipse() {
    var visibility = new PortalScreenVisibility();
    var opening = link(1, new Vec3(0, 0, -2)).entrance().endpoint();
    var projection = new Matrix4f().perspective((float) (Math.PI / 2), 1, .05f, 128);
    var ellipse = visibility.project(opening, Vec3.ZERO, projection, PortalScreenVisibility.SCREEN, null);
    visibility.useBundledAperture(false);
    var quad = visibility.project(opening, Vec3.ZERO, projection, PortalScreenVisibility.SCREEN, null);
    assertTrue(ellipse.right() < quad.right());
    assertEquals(.25, quad.right(), 1e-6);
    assertEquals(-.5, quad.bottom(), 1e-6);
  }

  @Test void openingGrowsAroundItsProjectedCenterUntilTheCameraReachesIt() {
    var visibility = new PortalScreenVisibility();
    var portal = link(1, new Vec3(.25, 0, -2)).entrance().endpoint();
    float scale = PortalOpeningAnimation.apertureScale(.5F);
    for (int y : new int[] {1, -1}) {
      var projection = new Matrix4f().perspective((float) (Math.PI / 2), 1, .05f, 128).scale(1, y, 1);
      var full = visibility.project(portal, Vec3.ZERO, projection, PortalScreenVisibility.SCREEN, null);
      var opening = visibility.project(portal, Vec3.ZERO, projection, full, null, 0, 0, scale);
      assertEquals(.125, (opening.left() + opening.right()) / 2, 1e-6);
      assertEquals((full.right() - full.left()) * scale, opening.right() - opening.left(), 1e-6);
      assertEquals((full.top() - full.bottom()) * scale, opening.top() - opening.bottom(), 1e-6);
      var raster = PortalSceneViewport.raster(opening, 1280, 720);
      assertEquals(Math.floor((opening.left() + 1) * 640) - 1, raster.x());
      assertEquals(Math.ceil((opening.right() + 1) * 640) + 1, raster.x() + raster.width());
      assertEquals(Math.floor((opening.bottom() + 1) * 360) - 1, raster.y());
      assertEquals(Math.ceil((opening.top() + 1) * 360) + 1, raster.y() + raster.height());
      var above = new Vec3(.25, .9, -1.5);
      var edge = visibility.project(portal, above, projection, PortalScreenVisibility.SCREEN, null);
      assertNotNull(edge);
      assertNull(visibility.project(portal, above, projection, edge, null, 0, 0, scale));
      var crossing = visibility.project(portal, new Vec3(.25, 0, -1.99), projection,
          PortalScreenVisibility.SCREEN, null, 0, 0, scale);
      assertEquals(PortalScreenVisibility.SCREEN, crossing);
    }
  }

  @Test void crossingTheEntranceDoesNotNarrowTheNextView() {
    var first = link(1, new Vec3(0, 0, -.01));
    var next = link(2, new Vec3(103, 0, -4));
    var projection = new Matrix4f().perspective((float) (Math.PI / 2), 1, .05f, 128);
    var views = PortalScenePlanner.plan(new PortalScreenVisibility(), TestLevel.DIMENSION, Vec3.ZERO,
        new Quaternionf(), projection, new Matrix4f(), (origin, range) -> origin.x < 50 ? List.of(first) : List.of(next),
        128, portal -> true, 1, Vec3.ZERO, null, link -> 8, 1280, 720);
    assertEquals(List.of(first, next), views.getFirst().path());
    assertEquals(PortalScreenVisibility.SCREEN, views.getLast().bounds());
  }

  @Test void aGrazingRayStillPassesAnOpeningThatStraddlesTheEyePlane() {
    var visibility = new PortalScreenVisibility();
    var projection = new Matrix4f().perspective((float) (Math.PI / 2), 1, .05f, 128);
    var opening = new PortalEndpoint(TestLevel.DIMENSION, new Vec3(.5, 0, -.2),
        new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1, 2);
    var parent = visibility.project(opening, Vec3.ZERO, projection, PortalScreenVisibility.SCREEN,
        null, 2.0 / 1920, 2.0 / 1920);
    double tangent = .5 / (.2 + .5 / PortalAperture.SURFACE_UV_SCALE);
    var child = link(1, new Vec3(100 * tangent, 0, -100)).entrance().endpoint();
    var bounds = visibility.project(child, Vec3.ZERO, projection, parent, null);
    assertNotNull(bounds);
    assertTrue(bounds.left() <= tangent && bounds.right() >= tangent);
  }

  private static PortalLink link(int index, Vec3 center) {
    var up = new Vec3(0, 1, 0);
    var entrance = new PortalEndpoint(TestLevel.DIMENSION, center, new Vec3(0, 0, 1), up, 1, 2);
    var exit = new PortalEndpoint(TestLevel.DIMENSION, new Vec3(100 * index, 0, 0), new Vec3(0, 0, -1), up, 1, 2);
    return new PortalLink(new UUID(0, index), 0,
        new PortalInstance(entrance, 0, 1, PortalGunVariant.STANDARD),
        new PortalInstance(exit, 0, 2, PortalGunVariant.STANDARD));
  }
}
