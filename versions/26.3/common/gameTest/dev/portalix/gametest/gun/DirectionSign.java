package dev.portalix.gametest.gun;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

final class DirectionSign {
  private DirectionSign() {}

  static void write(SignBlockEntity sign, Component label, Component arrow) {
    sign.setText(sign.getText(SignTextSlot.FRONT).asMutable().setLine(1, label).setLine(2, arrow)
        .asImmutable(), SignTextSlot.FRONT);
  }

  static Component arrow(SignBlockEntity sign) {
    return sign.getText(SignTextSlot.FRONT).getMessages(false).get(2);
  }
}
