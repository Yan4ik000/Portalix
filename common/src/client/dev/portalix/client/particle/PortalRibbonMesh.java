package dev.portalix.client.particle;

import dev.portalix.client.particle.PortalParticleProgram.Renderer;
import org.joml.Vector3f;

final class PortalRibbonMesh {
  private PortalRibbonMesh() {}

  static PortalParticleVertices build(
      PortalParticleSystem.Collection collection, Renderer.Rope parameters, int textureWidth) {
    var particles = collection.particles;
    int subdivisions = parameters.subdivisions();
    int segments = particles.size() - 1;
    // Adjacent quads share two vertices within a segment. Keep both samples
    // at a segment boundary: evaluating t=1 and t=0 can round differently.
    int samples = segments * (subdivisions + 1);
    float[] positions = new float[samples * 6];
    int[] colors = new int[samples];
    float[] scrolls = new float[samples];
    float offset = parameters.textureOffset();
    float scroll = (float) ((collection.timeline() * parameters.scrollRate()
        + offset + offset / textureWidth) % 1);

    var position = new Vector3f();
    var tangent = new Vector3f();
    var side = new Vector3f();
    var color = new Vector3f();
    var first = particles.getFirst();
    var startColor = ParticleColor.linearColor(first.rgb);
    var endColor = new Vector3f();
    float startAlpha = ParticleColor.packedAlpha(first.alpha * first.alpha2);
    int sample = 0;
    for (int i = 0; i < segments; i++) {
      var from = particles.get(i);
      var to = particles.get(i + 1);
      var b = from.position;
      var c = to.position;
      var a = i > 0 ? particles.get(i - 1).position : new Vector3f(b).mul(2).sub(c);
      var d = i + 1 < segments ? particles.get(i + 2).position : new Vector3f(c).mul(2).sub(b);
      float ra = i > 0 ? particles.get(i - 1).radius : 2 * from.radius - to.radius;
      float rd = i + 1 < segments ? particles.get(i + 2).radius : 2 * to.radius - from.radius;
      float advance = b.distance(c) * parameters.texelSize() / subdivisions;
      endColor.set(ParticleColor.linearColor(to.rgb.x),
          ParticleColor.linearColor(to.rgb.y), ParticleColor.linearColor(to.rgb.z));
      float endAlpha = ParticleColor.packedAlpha(to.alpha * to.alpha2);

      for (int step = 0; step <= subdivisions; step++) {
        if (step > 0) scroll += advance;
        float t = (float) step / subdivisions;
        position.set(
            ParticleSpline.position(a.x, b.x, c.x, d.x, t),
            ParticleSpline.position(a.y, b.y, c.y, d.y, t),
            ParticleSpline.position(a.z, b.z, c.z, d.z, t));
        tangent.set(
            ParticleSpline.tangent(a.x, b.x, c.x, d.x, t),
            ParticleSpline.tangent(a.y, b.y, c.y, d.y, t),
            ParticleSpline.tangent(a.z, b.z, c.z, d.z, t));
        side.set(from.normal).lerp(to.normal, t).cross(tangent);
        if (side.lengthSquared() > 0) side.normalize();
        float radius = ParticleSpline.position(ra, from.radius, to.radius, rd, t);
        PortalParticleVertices.point(positions, sample * 6, position, side, radius * -.5F);
        PortalParticleVertices.point(positions, sample * 6 + 3, position, side, radius * .5F);
        color.set(startColor).lerp(endColor, t);
        float alpha = startAlpha * (1 - t) + endAlpha * t;
        colors[sample] = PortalParticleVertices.color(color.x, color.y, color.z, alpha);
        scrolls[sample++] = scroll;
      }
      startColor.set(endColor);
      startAlpha = endAlpha;
    }
    return new PortalParticleVertices(positions, colors, scrolls, subdivisions, segments * subdivisions);
  }
}
