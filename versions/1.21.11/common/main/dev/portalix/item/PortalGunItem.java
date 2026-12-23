package dev.portalix.item;

import dev.portalix.compat.minecraft.InventoryAccess;
import dev.portalix.gun.GunMoisture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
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
  public boolean canDestroyBlock(
      ItemStack stack, BlockState state, Level level, BlockPos pos, LivingEntity user) {
    return false;
  }

  @Override
  public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
    PortalGunIdentity.ensure(stack);
    if (slot != EquipmentSlot.MAINHAND && entity instanceof Player player) {
      long since = GunMoisture.dryingSince(stack);
      if (since != GunMoisture.DRY) {
        long now = level.getGameTime();
        GunMoisture.update(stack, GunMoisture.blocked(since, now) && player.isInWater(), now);
      }
    }
    if (slot == EquipmentSlot.OFFHAND && entity instanceof Player player) {
      player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
      if (!player.getInventory().add(stack)) {
        InventoryAccess.dropOverflow(player, stack);
      }
    }
  }
}
