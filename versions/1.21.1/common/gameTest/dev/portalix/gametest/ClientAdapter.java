package dev.portalix.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

final class ClientAdapter {
  static void selectFirst(Player player) {
    player.getInventory().selected = 0;
  }

  static String backend() {
    return "OpenGL";
  }

  static void message(Minecraft client, String text) {
    client.gui.setOverlayMessage(Component.literal(text), false);
  }

  static boolean ready(Minecraft client) {
    return client.getOverlay() == null;
  }

  static void capture(Minecraft client, Consumer<NativeImage> callback) {
    callback.accept(Screenshot.takeScreenshot(MinecraftRenderAccess.mainTarget(client)));
  }

  static int[] pixels(NativeImage image) {
    return image.makePixelArray();
  }
}
