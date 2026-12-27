package dev.portalix.client.portal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.particle.PortalParticleMesh.Batch;
import dev.portalix.client.particle.PortalParticleMesh.Extent;
import dev.portalix.client.particle.ParticleTexture;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class PortalScreenRegionTest {
  private static final int WIDTH = 1920;
  private static final int HEIGHT = 1080;

  private static PortalEndpoint endpoint(Vec3 center, Vec3 normal, Vec3 up) {
    return new PortalEndpoint(TestLevel.DIMENSION, center, normal, up, 1, 2);
  }

  @Test void coveredOpeningHidesEveryScenePixelEvenWithCustomNoise() {
    var animation = new PortalOpeningAnimation(0, false);
    animation.link(true, .05);
    assertTrue(animation.coversView(.15));
    assertFalse(animation.coversView(.5));
    // The centre has the weakest rim. Check both ends of the noise range
    // and the fade between them against the blend in portal_surface.glsl.
    for (int step = 50; step <= 500; step++) {
      double time = step / 1000.0;
      if (!animation.coversView(time)) continue;
      float radius = PortalOpeningAnimation.apertureScale(animation.openingProgress(time));
      double opacity = animation.unlinkedOpacity(time);
      double rim = Math.max(0, 1 - radius / .3) * Math.max(opacity, Math.min(1, 2.5 * Math.sqrt(radius)));
      for (int green = 0; green <= 255; green++) {
        double noise = green / 255.0;
        double edge = 1 - smoothstep((noise - rim + .875) / 1.75);
        double fade = 1 - smoothstep((1 - opacity) / Math.max(1.0e-30, noise));
        assertTrue(1.5 * (rim * edge + fade) >= 1);
      }
    }

    var existing = new PortalOpeningAnimation(0, false);
    existing.link(true, 1);
    assertTrue(existing.coversView(1));
    assertFalse(existing.coversView(1.01));
  }

  private static double smoothstep(double t) {
    t = Math.clamp(t, 0, 1);
    return t * t * (3 - 2 * t);
  }

  @Test void deferredGeometrySurvivesPreparingAnotherSurface() {
    var surfaces = new PortalSurfaceMesh();
    var projection = new Matrix4f().perspective(1.1F, 1, .05F, 128);
    var portal = endpoint(new Vec3(0, 0, -4), new Vec3(0, 0, 1), new Vec3(0, 1, 0));
    var first = surfaces.mesh(portal, Vec3.ZERO, projection);
    assertEquals(4, first.size());
    var expected = new ArrayList<>(first);
    assertTrue(surfaces.mesh(portal, new Vec3(0, 0, -8), projection).isEmpty());
    assertEquals(expected, first);
  }

  @Test void croppedParticleBatchesKeepCrossingQuadsAndDrawOrder() {
    var surfaces = new PortalSurfaceMesh();
    var texture = ParticleTexture.portalix("test");
    var wide = new Batch(texture, false, false, List.of(), new Extent(1, .1F, 0), null);
    var small = new Batch(texture, false, false, List.of(), new Extent(.1F, .1F, 0), null);
    var tall = new Batch(texture, false, false, List.of(), new Extent(.1F, 1, 0), null);
    var batches = List.of(wide, small, tall, wide);
    var projection = new Matrix4f().perspective((float) Math.PI / 2, 1, .05F, 100);
    var basis = new Matrix4f();
    var edge = new Vec3(2.5, 0, -2);
    assertEquals(List.of(wide, wide),
        surfaces.visibleParticles(batches, projection, basis, edge, 1));
    assertEquals(List.of(tall), surfaces.visibleParticles(
        batches, projection, new Matrix4f().rotateZ((float) Math.PI / 2), edge, 1));
    assertTrue(surfaces.visibleParticles(batches, projection, basis, edge, .5F).isEmpty());
    assertEquals(batches, surfaces.visibleParticles(
        batches, projection, basis, new Vec3(0, 0, -.01), 1));
    assertTrue(surfaces.visibleParticles(
        batches, projection, basis, new Vec3(0, 0, 2), 1).isEmpty());
  }

  @Test void openingCopyIncludesDisplacedSamplesAndTheirFilteringNeighbours() {
    var perspective = new Matrix4f().perspective(1.1F, (float) WIDTH / HEIGHT, .05F, 128);
    check(endpoint(new Vec3(.8, -.2, -6), new Vec3(0, 0, 1), new Vec3(0, 1, 0)), perspective, true);
    check(endpoint(new Vec3(5.25, -.2, -5), new Vec3(0, 0, 1), new Vec3(0, 1, 0)), perspective, true);
    check(endpoint(new Vec3(-.2, 0, -.95), new Vec3(1, 0, 0), new Vec3(0, 1, 0)),
        new Matrix4f(perspective).rotateY(-.31F).rotateZ(.35F), false);
    check(endpoint(new Vec3(.3, -.65, -2.0), new Vec3(0, 1, 0), new Vec3(0, 0, -1)),
        new Matrix4f(perspective).rotateX(-.2F).rotateZ(-.31F), false);
  }

  private static void check(PortalEndpoint portal, Matrix4f projection, boolean expectBounded) {
    var surfaces = new PortalSurfaceMesh();
    var mesh = surfaces.mesh(portal, Vec3.ZERO, projection);
    assertTrue(mesh.size() >= 3);
    var raster = PortalScreenRegion.project(mesh, projection, WIDTH, HEIGHT);
    var basis = surfaces.basis(portal);
    for (float opening : new float[] {.1F, .36F, .6F, .81F, .95F}) {
      var copied = raster.openingRefraction(mesh, projection, basis, opening, WIDTH, HEIGHT);
      if (expectBounded) assertTrue((long) copied.width() * copied.height() < WIDTH * HEIGHT / 2);

      for (int row = 0; row <= 40; row++) {
        for (int column = 0; column <= 40; column++) {
          float u = column / 40F, v = row / 40F;
          var point = PortalSurfaceMesh.point(portal, u, v);
          var uv = projected(projection, point);
          if (uv.w <= 0 || uv.x < 0 || uv.x > 1 || uv.y < 0 || uv.y > 1) continue;

          var tangent = projected(projection, point.add(portal.right().scale(PortalSurfaceMesh.GRID_STEP_X)));
          var bitangent = projected(projection, point.add(portal.up().scale(PortalSurfaceMesh.GRID_STEP_Y)));
          double x = (2 * u - 1) * PortalSurfaceMesh.UV_SCALE;
          double y = (2 * v - 1) * PortalSurfaceMesh.UV_SCALE;
          double radius = Math.hypot(x, y);
          double aperture = PortalOpeningAnimation.apertureScale(opening);
          double smooth = Math.clamp(3 - 2 * radius / Math.sqrt(aperture), 0, 1);
          double strength = radius == 0 ? 0
              : 32 * aperture * (1 - Math.pow(Math.min(radius, 1), 64))
                  * (3 - 2 * smooth) * smooth * smooth / radius;
          double sampleX = uv.x + strength * (-x * (tangent.x - uv.x) + y * (bitangent.x - uv.x));
          double sampleY = uv.y + strength * (-x * (tangent.y - uv.y) + y * (bitangent.y - uv.y));
          assertTapsInside(sampleX, WIDTH, copied.x(), copied.width());
          assertTapsInside(sampleY, HEIGHT, copied.y(), copied.height());
        }
      }
    }
  }

  private static Vector4f projected(Matrix4f projection, Vec3 point) {
    var clip = projection.transform(new Vector4f((float) point.x, (float) point.y, (float) point.z, 1));
    clip.x = clip.x / clip.w * .5F + .5F;
    clip.y = clip.y / clip.w * .5F + .5F;
    return clip;
  }

  private static void assertTapsInside(double uv, int size, int start, int span) {
    int lo = (int) Math.floor(uv * size - .5);
    assertTrue(Math.clamp(lo, 0, size - 1) >= start);
    assertTrue(Math.clamp(lo + 1, 0, size - 1) < start + span);
  }
}
