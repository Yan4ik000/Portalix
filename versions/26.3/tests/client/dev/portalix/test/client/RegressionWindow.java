package dev.portalix.test.client;

import com.mojang.blaze3d.platform.Window;
import dev.portalix.test.client.mixin.WindowAccessor;

final class RegressionWindow {
  private RegressionWindow() {}

  static boolean fullscreen(Window window) {
    return ((WindowAccessor) (Object) window).portalix$isFullscreen();
  }

  static boolean minimized(Window window) {
    return window.isIconified();
  }
}
