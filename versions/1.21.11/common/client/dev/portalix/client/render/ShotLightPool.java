package dev.portalix.client.render;

import com.mojang.blaze3d.resource.ResourceDescriptor;
import dev.portalix.client.mixin.scene.GameRendererAccessor;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Minecraft;

final class ShotLightPool<T> implements AutoCloseable {
  private ResourceDescriptor<T> primaryDescriptor;
  private T primary;

  Use<T> acquire(ResourceDescriptor<T> descriptor) {
    if (PortalSceneManager.isPortalView()) {
      var pool = ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).portalix$resources();
      var targets = pool.acquire(descriptor);
      return new Use<>(targets, () -> pool.release(descriptor, targets));
    }

    if (!descriptor.equals(primaryDescriptor)) {
      close();
      primary = descriptor.allocate();
      primaryDescriptor = descriptor;
    }
    return new Use<>(primary, null);
  }

  @Override
  public void close() {
    var descriptor = primaryDescriptor;
    var targets = primary;
    primaryDescriptor = null;
    primary = null;
    if (descriptor != null) descriptor.free(targets);
  }

  record Use<T>(T targets, Runnable release) implements AutoCloseable {
    @Override
    public void close() {
      if (release != null) release.run();
    }
  }
}
