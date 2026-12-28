package dev.portalix.paper.mixin.bootstrap;

import dev.portalix.server.PortalServerEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.kyori.adventure.text.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
  @Inject(method = "remove(Lnet/minecraft/server/level/ServerPlayer;Lnet/kyori/adventure/text/Component;)Lnet/kyori/adventure/text/Component;",
      at = @At("HEAD"))
  private void portalix$disconnect(ServerPlayer player, Component message, CallbackInfoReturnable<Component> cir) {
    PortalServerEvents.disconnected(player);
  }
}
