package dev.portalix.client.render;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public final class ParticleRenderTypes {
  private static final Map<Material, Material> MATERIALS = new HashMap<>();

  private ParticleRenderTypes() {}

  public record Material(ResourceLocation texture, int overbright, boolean ignoreDepth,
      boolean spritecard, boolean tinted, boolean linear) {
    PortalShader shader() {
      return PortalShader.particle(overbright, spritecard, tinted, linear);
    }
  }

  public static Material effect(ResourceLocation texture, int overbright, boolean ignoreDepth) {
    return material(new Material(texture, overbright, ignoreDepth, false, false, false));
  }

  public static Material spritecard(ResourceLocation texture, int overbright, boolean ignoreDepth) {
    return material(new Material(texture, overbright, ignoreDepth, true, false, false));
  }

  public static Material shot(ResourceLocation texture, ShotParticleMaterial material) {
    return material(new Material(texture, material.overbright, false, true, material.tinted, true));
  }

  private static Material material(Material key) {
    return MATERIALS.computeIfAbsent(key, material -> material);
  }

  public static void clear() {
    MATERIALS.clear();
  }
}
