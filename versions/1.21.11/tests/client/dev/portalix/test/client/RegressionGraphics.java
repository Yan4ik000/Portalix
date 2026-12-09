package dev.portalix.test.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.compat.minecraft.GuiAccess;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

final class RegressionGraphics {
  private RegressionGraphics() {}

  static String backend(Logger logger) {
    var device = RenderSystem.getDevice();
    String name = device.getBackendName();
    logger.info("Using graphics backend {}, {}", name, device.getImplementationInformation());
    return name;
  }

  static void windowDiagnostics(Minecraft client, Map<String, Object> values) {
    var window = client.getWindow();
    values.put("minimized", RegressionWindow.minimized(window));
    values.put("focused", RegressionClientWorld.focused(client));
  }

  static boolean hasOverlay(Minecraft client) {
    return client.getOverlay() != null;
  }

  static boolean renderedHudHidden(Minecraft client) {
    return GuiAccess.hidden(client);
  }

  static void showCaption(Minecraft client, Component message) {
    client.gui.setOverlayMessage(message, false);
  }

  static void toggleHud(Minecraft client) {
    client.options.hideGui = !client.options.hideGui;
  }

  static void toggleHud(Minecraft client, ScenarioInput input) {
    toggleHud(client);
  }

  static void maximizeEntityDistance(Options settings) {
    settings.entityDistanceScaling().set(5.0);
  }

  static void maximize(OptionInstance<Integer> setting) {
    if (!(setting.values() instanceof OptionInstance.IntRange range))
      throw new AssertionError("Expected a bounded graphics slider: " + setting);
    setting.set(range.maxInclusive());
  }
}
