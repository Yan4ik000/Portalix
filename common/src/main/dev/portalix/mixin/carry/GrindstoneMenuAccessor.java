package dev.portalix.mixin.carry;

import dev.portalix.carry.CarryBlockRules.WorkstationMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GrindstoneMenu.class)
public interface GrindstoneMenuAccessor extends WorkstationMenu {
  @Override
  @Accessor("access")
  ContainerLevelAccess portalix$workstation();
}
