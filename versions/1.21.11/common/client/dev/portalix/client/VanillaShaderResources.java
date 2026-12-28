package dev.portalix.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

final class VanillaShaderResources {
  private VanillaShaderResources() {}

  static boolean bundledShotComposite(ResourceManager resources) {
    return matches(resources, "shaders/core/screenquad.vsh");
  }

  static boolean bundledPortalRefraction(ResourceManager resources) {
    return false;
  }

  static boolean matches(ResourceManager resources, String... paths) {
    var vanilla = Minecraft.getInstance().getVanillaPackResources();
    for (String path : paths) {
      var resource = resources.getResource(Identifier.withDefaultNamespace(path)).orElse(null);
      if (resource == null || resource.source() != vanilla) return false;
    }
    return true;
  }
}
