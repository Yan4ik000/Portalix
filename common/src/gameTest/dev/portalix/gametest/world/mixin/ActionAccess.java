package dev.portalix.gametest.world.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface ActionAccess {
  @Invoker("startAttack")
  boolean portalix$attack();

  @Invoker("startUseItem")
  void portalix$use();
}
