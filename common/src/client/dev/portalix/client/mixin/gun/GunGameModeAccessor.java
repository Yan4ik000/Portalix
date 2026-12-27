package dev.portalix.client.mixin.gun;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface GunGameModeAccessor {
  @Invoker("ensureHasSentCarriedItem")
  void portalix$syncSelectedSlot();
}
