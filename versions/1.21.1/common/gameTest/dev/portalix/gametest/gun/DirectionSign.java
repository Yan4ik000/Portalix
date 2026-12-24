package dev.portalix.gametest.gun;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;

final class DirectionSign {
  private DirectionSign() {}

  static void write(SignBlockEntity sign, Component label, Component arrow) {
    sign.setText(sign.getFrontText().setMessage(1, label).setMessage(2, arrow), true);
  }

  static Component arrow(SignBlockEntity sign) {
    return sign.getFrontText().getMessage(2, false);
  }
}
