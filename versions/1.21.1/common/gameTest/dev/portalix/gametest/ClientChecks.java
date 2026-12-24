package dev.portalix.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.gametest.mixin.KeyboardProbe;
import dev.portalix.gametest.mixin.ScrollProbe;
import net.minecraft.client.Minecraft;

public final class ClientChecks {
  private ClientChecks() {}

  public static float partialTick(Minecraft mc) {
    return mc.getTimer().getGameTimeDeltaPartialTick(true);
  }

  static boolean oit(Minecraft mc) {
    return false;
  }

  static int fpsLimit(Minecraft mc) {
    return mc.getWindow().getFramerateLimit();
  }

  static boolean inputBlocked(Minecraft mc) {
    long handle = mc.getWindow().getWindow();
    var inventory = mc.player.getInventory();
    int slot = inventory.selected;
    ((ScrollProbe) mc.mouseHandler).portalix$scroll(handle, 0, 1);
    ((KeyboardProbe) mc.keyboardHandler).portalix$keyPress(handle, InputConstants.KEY_ESCAPE, 0, InputConstants.PRESS, 0);
    return inventory.selected == slot;
  }
}
