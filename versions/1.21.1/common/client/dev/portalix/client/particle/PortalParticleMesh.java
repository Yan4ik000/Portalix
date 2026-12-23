package dev.portalix.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.PortalixMod;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.particle.PortalParticleProgram.Renderer;
import dev.portalix.resource.ModAssetLoader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

public final class PortalParticleMesh {
  private static final Map<String, Material> MATERIALS = materials();

  private record Material(
      ResourceLocation texture, int width, int orientation, boolean additive, boolean refract) {}

  private static Map<String, Material> materials() {
    var definitions = ModAssetLoader.json("/assets/portalix/portals/materials.json");
    Map<String, Material> materials = new HashMap<>();
    definitions
        .asMap()
        .forEach(
            (name, value) -> {
              var material = value.getAsJsonObject();
              materials.put(
                  name,
                  new Material(
                      PortalixMod.id("textures/portals/" + material.get("texture").getAsString() + ".png"),
                      material.get("textureWidth").getAsInt(),
                      material.get("orientation").getAsInt(),
                      material.get("additive").getAsBoolean(),
                      material.get("refract").getAsBoolean()));
            });
    return Map.copyOf(materials);
  }

  public record Vertex(float x, float y, float z, float u, float v, int color) {}

  public record Extent(float x, float y, float z) {
    public boolean visible(Matrix4fc clip) {
      return clip.testAab(-x, -y, -z, x, y, z);
    }
  }

  public record Batch(
      ResourceLocation texture,
      boolean refract,
      boolean additive,
      List<Vertex> vertices,
      Extent extent,
      Object persistentKey) {
    public void write(VertexConsumer builder) {
      PortalParticleVertices.write(vertices, builder);
    }
  }

  private record Cached(long revision, Vector3f right, Vector3f up, int stride, Batch batch) {}

  private final Map<PortalParticleSystem.Collection, Cached> cache = new IdentityHashMap<>();

  List<Batch> build(
      PortalParticleEffect effect,
      PortalEndpoint endpoint,
      Vec3 cameraRight,
      Vec3 cameraUp,
      int stride) {
    List<Batch> result = new ArrayList<>();
    var collections = effect.collections();
    cache.keySet().retainAll(collections);
    Vector3f right = local(cameraRight, endpoint), up = local(cameraUp, endpoint);
    for (var collection : collections) {
      if (collection.particles.isEmpty()) continue;
      Renderer renderer = collection.program.renderer;
      boolean rope = renderer instanceof Renderer.Rope;
      Cached cached = cache.get(collection);
      if (cached != null
          && cached.revision == collection.simulation.revision()
          && (rope
              || cached.stride == stride && cached.right.equals(right) && cached.up.equals(up))) {
        if (cached.batch != null) result.add(cached.batch);
        continue;
      }
      String materialName = collection.program.material;
      Material material = MATERIALS.get(materialName);
      if (material == null)
        throw new IllegalStateException("Unported portal material: " + materialName);
      var vertices = PortalParticleVertices.build(
          collection, right, up, stride, material.width, material.orientation);
      Batch batch =
          vertices == null
              ? null
              : new Batch(
                  material.texture,
                  material.refract,
                  material.additive,
                  vertices,
                  vertices.extent(),
                  rope ? collection : null);
      cache.put(collection, new Cached(collection.simulation.revision(), right, up, stride, batch));
      if (batch != null) result.add(batch);
    }
    return List.copyOf(result);
  }

  private static Vector3f local(Vec3 vector, PortalEndpoint portal) {
    return new Vector3f(
        (float) vector.dot(portal.right()),
        (float) vector.dot(portal.up()),
        (float) vector.dot(portal.normal()));
  }
}
