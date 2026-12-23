package dev.portalix.client.compat.minecraft;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;

public abstract class SteppedSlider extends AbstractSliderButton {
  protected SteppedSlider(int width) {
    super(0, 0, width, DEFAULT_HEIGHT, CommonComponents.EMPTY, 0);
  }

  protected abstract void step(int direction);

  @Override
  public boolean keyPressed(KeyEvent event) {
    if (canChangeValue && (event.isLeft() || event.isRight())) {
      step(event.isLeft() ? -1 : 1);
      return true;
    }
    return super.keyPressed(event);
  }
}
