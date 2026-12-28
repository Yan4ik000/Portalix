package dev.portalix.mixin.carry;

import dev.portalix.carry.CarryBlockRules.WorkstationMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StonecutterMenu.class)
public interface StonecutterMenuAccessor extends WorkstationMenu {
  @Override
  @Accessor("access")
  ContainerLevelAccess portalix$workstation();
}
