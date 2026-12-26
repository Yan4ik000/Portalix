package dev.portalix.client.compat.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;

public final class GuiAccess {
  private GuiAccess() {}

  public static Screen screen(Minecraft client) {
    return client.screen;
  }

  public static void setScreen(Minecraft client, Screen screen) {
    client.setScreen(screen);
  }

  public static GuiRenderState renderState(Minecraft client) {
    return client.gameRenderer.getGameRenderState().guiRenderState;
  }

  public static boolean hidden(Minecraft client) {
    return client.options.hideGui;
  }

  public static void addChatMessage(Minecraft client, Component message) {
    client.gui.getChat().addClientSystemMessage(message);
  }
}
