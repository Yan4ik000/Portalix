package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.platform.ModPresence;
import org.joml.Matrix4f;

public final class IrisShaders {
  private IrisShaders() {}

  public static boolean available() {
    return ModPresence.INSTANCE.isLoaded("iris");
  }

  public static boolean active() {
    return ShaderBackend.INSTANCE != null && ShaderBackend.INSTANCE.active();
  }

  public static boolean shadowPass() {
    return ShaderBackend.INSTANCE != null && ShaderBackend.INSTANCE.shadowPass();
  }

  public static void invalidatePrimaryHistory() {
    if (ShaderBackend.INSTANCE != null) ShaderBackend.INSTANCE.invalidatePrimaryHistory();
  }

  public static void applyShadowMatrices(Matrix4f projection, Matrix4f rotation) {
    ShaderBackend.INSTANCE.shadowMatrices(projection, rotation);
  }

  public static boolean vanillaEntityShadows() {
    return ShaderBackend.INSTANCE == null || ShaderBackend.INSTANCE.vanillaEntityShadows();
  }

  public static ShaderBackend.PortalDepthTextures portalDepthTextures() {
    return active() ? ShaderBackend.INSTANCE.portalDepthTextures() : null;
  }
}
