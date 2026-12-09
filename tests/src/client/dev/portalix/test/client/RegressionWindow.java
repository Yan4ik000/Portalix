package dev.portalix.test.client;

import com.mojang.blaze3d.platform.Window;

final class RegressionWindow {
  private RegressionWindow() {}

  static boolean fullscreen(Window window) {
    return window.isFullscreen();
  }

  static boolean minimized(Window window) {
    return window.isMinimized();
  }
}
