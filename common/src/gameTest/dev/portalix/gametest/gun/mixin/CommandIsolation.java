package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.network.gun.GunCommand;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.portalix.server.GunCommandHandler", remap = false)
abstract class CommandIsolation {
  @Inject(method = "receiveCommand", at = @At("HEAD"), cancellable = true)
  private void course$animation(ServerPlayer player, GunCommand command, CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe != null && probe.respond(player, command)) ci.cancel();
  }
}
