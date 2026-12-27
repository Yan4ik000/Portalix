package dev.portalix.client.particle;

import dev.portalix.PortalixMod;
import net.minecraft.resources.Identifier;

public record ParticleTexture(Identifier id) {
  public static ParticleTexture portalix(String path) {
    return new ParticleTexture(PortalixMod.id(path));
  }

  static ParticleTexture parse(String location) {
    return new ParticleTexture(Identifier.parse(location));
  }
}
