package dev.portalix.item;

import net.minecraft.world.inventory.Slot;

abstract class CopiedSlot extends Slot {
  protected final Slot original;

  CopiedSlot(Slot original) {
    super(original.container, original.getContainerSlot(), original.x, original.y, original.getSection());
    this.original = original;
  }
}
