package dev.portalix.test.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

final class RegressionGraphics {
  private RegressionGraphics() {}

  static String backend(Logger logger) {
    return RenderSystem.getDevice().getDeviceInfo().backendName();
  }

  static void windowDiagnostics(Minecraft client, Map<String, Object> values) {
    var window = client.getWindow();
    values.put("surfaceAcquired", client.windowSurface().isAcquired());
    values.put("minimized", RegressionWindow.minimized(window));
    values.put("focused", window.isFocused());
  }

  static boolean hasOverlay(Minecraft client) {
    return client.gui.overlay() != null;
  }

  static boolean renderedHudHidden(Minecraft client) {
    return client.gameRenderer.gameRenderState().guiRenderState.isHudHidden;
  }

  static void showCaption(Minecraft client, Component message) {
    client.gui.hud.setOverlayMessage(message, false);
  }

  static void toggleHud(Minecraft client) {
    client.gui.hud.toggle();
  }

  static void toggleHud(Minecraft client, ScenarioInput input) {
    input.click(client.options.keyToggleGui);
  }

  static void maximizeEntityDistance(Options settings) {
    maximize(settings.entityDistanceScaling());
  }

  @SuppressWarnings("unchecked")
  static <T> void maximize(OptionInstance<T> setting) {
    if (!(setting.values() instanceof OptionInstance.SliderableValueSet<?> slider))
      throw new AssertionError("Expected a bounded graphics slider: " + setting);
    setting.set(((OptionInstance.SliderableValueSet<T>) slider).fromSliderValue(1));
  }
}
