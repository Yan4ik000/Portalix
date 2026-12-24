package dev.portalix.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

final class ClientAdapter {
  static void selectFirst(Player player) {
    player.getInventory().setSelectedSlot(0);
  }

  static String backend() {
    return RenderSystem.getDevice().getDeviceInfo().backendName();
  }

  static void message(Minecraft client, String text) {
    client.gui.hud.setOverlayMessage(Component.literal(text), false);
  }

  static boolean ready(Minecraft client) {
    return client.gui.overlay() == null;
  }

  static void capture(Minecraft client, Consumer<NativeImage> callback) {
    Screenshot.takeScreenshot(MinecraftRenderAccess.mainTarget(client), callback);
  }

  static int[] pixels(NativeImage image) {
    return image.getPixels();
  }
}
