package dev.portalix.mixin.carry;

import dev.portalix.carry.CarryBlockRules.WorkstationMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EnchantmentMenu.class)
public interface EnchantmentMenuAccessor extends WorkstationMenu {
  @Override
  @Accessor("access")
  ContainerLevelAccess portalix$workstation();
}
