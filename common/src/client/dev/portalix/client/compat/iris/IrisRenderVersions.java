package dev.portalix.client.compat.iris;

public final class IrisRenderVersions {
  public static final boolean NATIVE_BACKEND = IrisRenderVersions.class.getClassLoader()
      .getResource("net/irisshaders/iris/backend/RenderBackend.class") != null;

  private IrisRenderVersions() {}
}
