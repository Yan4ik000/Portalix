package dev.portalix.gametest;

import net.minecraft.client.Minecraft;

public final class ClientChecks {
  private ClientChecks() {}

  public static float partialTick(Minecraft mc) {
    return mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
  }

  static boolean oit(Minecraft mc) {
    return mc.gameRenderer.useImprovedTransparency();
  }

  static int fpsLimit(Minecraft mc) {
    return mc.getFramerateLimitTracker().getFramerateLimit();
  }
}
