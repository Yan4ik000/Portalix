package dev.portalix.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.gametest.mixin.KeyboardProbe;
import dev.portalix.gametest.mixin.ScrollProbe;
import net.minecraft.client.Minecraft;

final class ClientInput {
  private ClientInput() {}

  static void scrollAndPressEscape(Minecraft mc) {
    long handle = mc.getWindow().getWindow();
    ((ScrollProbe) mc.mouseHandler).portalix$scroll(handle, 0, 1);
    ((KeyboardProbe) mc.keyboardHandler).portalix$keyPress(handle, InputConstants.KEY_ESCAPE, 0, InputConstants.PRESS, 0);
  }
}
