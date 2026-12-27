package dev.portalix.client.particle;

import dev.portalix.PortalixMod;
import net.minecraft.resources.ResourceLocation;

public record ParticleTexture(ResourceLocation id) {
  public static ParticleTexture portalix(String path) {
    return new ParticleTexture(PortalixMod.id(path));
  }

  static ParticleTexture parse(String location) {
    return new ParticleTexture(ResourceLocation.parse(location));
  }
}
