package dev.portalix.test.client;

import net.minecraft.client.Minecraft;

final class RegressionTransparency {
  private static final String REQUESTED = System.getProperty("portalix.test.transparency", "");

  private RegressionTransparency() {}

  static void configure(Minecraft client) {
    if (!REQUESTED.isEmpty()) client.options.improvedTransparency().set(REQUESTED.equals("oit"));
  }

  static String current(Minecraft client) {
    String mode = client.gameRenderer.useImprovedTransparency() ? "oit" : "classic";
    ClientAssertions.check(REQUESTED.isEmpty() || REQUESTED.equals(mode),
        "Requested " + REQUESTED + " transparency but the renderer uses " + mode);
    return mode;
  }
}
