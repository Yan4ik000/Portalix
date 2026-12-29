package dev.portalix.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.gametest.mixin.KeyboardProbe;
import dev.portalix.gametest.mixin.ScrollProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

final class ClientInput {
  private ClientInput() {}

  static void scrollAndPressEscape(Minecraft mc) {
    long handle = mc.getWindow().handle();
    ((ScrollProbe) mc.mouseHandler).portalix$scroll(handle, 0, 1);
    var escape = new KeyEvent(InputConstants.KEY_ESCAPE, InputConstants.KEY_ESCAPE, 0, false);
    ((KeyboardProbe) mc.keyboardHandler).portalix$keyPress(handle, InputConstants.PRESS, escape);
  }
}
