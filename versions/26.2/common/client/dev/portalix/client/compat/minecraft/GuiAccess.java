package dev.portalix.client.compat.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;

public final class GuiAccess {
  private GuiAccess() {}

  public static Screen screen(Minecraft client) {
    return client.gui.screen();
  }

  public static void setScreen(Minecraft client, Screen screen) {
    client.gui.setScreen(screen);
  }

  public static GuiRenderState renderState(Minecraft client) {
    return client.gameRenderer.gameRenderState().guiRenderState;
  }

  public static boolean hidden(Minecraft client) {
    return client.gui.hud.isHidden();
  }

  public static void addChatMessage(Minecraft client, Component message) {
    client.gui.hud.getChat().addClientSystemMessage(message);
  }
}
