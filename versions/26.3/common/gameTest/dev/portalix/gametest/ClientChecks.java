package dev.portalix.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.gametest.mixin.KeyboardProbe;
import dev.portalix.gametest.mixin.ScrollProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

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

  static boolean inputBlocked(Minecraft mc) {
    long handle = mc.getWindow().handle();
    var inventory = mc.player.getInventory();
    int slot = inventory.getSelectedSlot();
    ((ScrollProbe) mc.mouseHandler).portalix$scroll(handle, 0, 1);
    ((KeyboardProbe) mc.keyboardHandler).portalix$keyPress(handle, InputConstants.PRESS, new KeyEvent(InputConstants.KEY_ESCAPE, InputConstants.KEY_ESCAPE, 0));
    return inventory.getSelectedSlot() == slot;
  }
}
