package dev.portalix.client;

import dev.portalix.client.portal.render.OitPortalRefraction;
import dev.portalix.client.portal.render.OitWavePipelines;
import dev.portalix.client.render.ShotLightPass;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

final class VanillaShaderResources {
  private VanillaShaderResources() {}

  static boolean bundledShotComposite(ResourceManager resources) {
    return matches(resources, ShotLightPass.vanillaShaderResources());
  }

  static boolean bundledPortalRefraction(ResourceManager resources) {
    return matches(resources, OitWavePipelines.vanillaShaderResources())
        && ModResourceReload.bundledShaders(resources, OitPortalRefraction.shaderResources());
  }

  static boolean matches(ResourceManager resources, String... paths) {
    var vanilla = Minecraft.getInstance().getVanillaPackResources().fullResources();
    for (String path : paths) {
      var id = Identifier.withDefaultNamespace(path);
      var resource = resources.getResource(id).orElse(null);
      var bundled = vanilla.getResource(PackType.CLIENT_RESOURCES, id);
      if (resource == null || bundled == null) return false;
      try (var active = resource.open(); var original = bundled.get()) {
        if (!ModResourceReload.matchesBundled(active, original)) return false;
      } catch (IOException _) {
        return false;
      }
    }
    return true;
  }
}
