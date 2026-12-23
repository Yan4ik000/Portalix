package dev.portalix.item;

import dev.portalix.compat.minecraft.InventoryAccess;
import dev.portalix.gun.GunMoisture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class PortalGunItem extends Item {
  private final PortalGunVariant variant;

  public PortalGunItem(Properties properties, PortalGunVariant variant) {
    super(properties);
    this.variant = variant;
  }

  public PortalGunVariant variant() {
    return variant;
  }

  @Override
  public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player user) {
    return false;
  }

  @Override
  public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
    if (level.isClientSide()) return;
    PortalGunIdentity.ensure(stack);
    if (!selected && entity instanceof Player player) {
      long since = GunMoisture.dryingSince(stack);
      if (since != GunMoisture.DRY) {
        long now = level.getGameTime();
        GunMoisture.update(stack, GunMoisture.blocked(since, now) && player.isInWater(), now);
      }
    }
    if (entity instanceof Player player && player.getOffhandItem() == stack) {
      player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
      if (!player.getInventory().add(stack)) {
        InventoryAccess.dropOverflow(player, stack);
      }
    }
  }
}
