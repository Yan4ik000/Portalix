package dev.portalix.item;

import dev.portalix.compat.minecraft.InventoryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LevelEvent;

public final class GrindstoneSlot extends CopiedSlot {
  private final Container inputs;
  private final ContainerLevelAccess access;

  public GrindstoneSlot(Slot original, Container inputs, ContainerLevelAccess access) {
    super(original);
    this.inputs = inputs;
    this.access = access;
  }

  @Override
  public boolean mayPlace(ItemStack stack) {
    return (container == inputs && PotatOS.attached(stack)) || original.mayPlace(stack);
  }

  @Override
  public void onTake(Player player, ItemStack stack) {
    // Shift-click can empty the output stack before onTake, so identify the operation by its input.
    int gun = inputs.getItem(0).isEmpty() ? 1 : 0;
    if (container == inputs || !inputs.getItem(1 - gun).isEmpty() || !PotatOS.attached(inputs.getItem(gun))) {
      original.onTake(player, stack);
      return;
    }

    inputs.setItem(gun, ItemStack.EMPTY);
    if (player instanceof ServerPlayer serverPlayer) {
      InventoryAccess.returnItem(serverPlayer, new ItemStack(ModItems.POTATOS.get()));
      access.execute((level, pos) -> level.levelEvent(LevelEvent.SOUND_GRINDSTONE_USED, pos, 0));
    }
  }
}
