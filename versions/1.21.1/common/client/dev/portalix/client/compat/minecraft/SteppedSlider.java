package dev.portalix.client.compat.minecraft;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import org.lwjgl.glfw.GLFW;

public abstract class SteppedSlider extends AbstractSliderButton {
  protected SteppedSlider(int width) {
    super(0, 0, width, 20, CommonComponents.EMPTY, 0);
  }

  protected abstract void step(int direction);

  @Override
  public boolean keyPressed(int key, int scanCode, int modifiers) {
    if (canChangeValue && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
      step(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
      return true;
    }
    return super.keyPressed(key, scanCode, modifiers);
  }
}
