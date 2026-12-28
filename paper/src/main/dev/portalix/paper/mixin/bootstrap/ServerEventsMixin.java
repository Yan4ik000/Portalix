package dev.portalix.paper.mixin.bootstrap;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.server.PortalServerEvents;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class ServerEventsMixin {
  @ModifyExpressionValue(method = "runServer", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/MinecraftServer;initServer()Z"))
  private boolean portalix$started(boolean initialized) {
    if (initialized) PortalServerEvents.started((MinecraftServer) (Object) this);
    return initialized;
  }

  @Inject(method = "tickServer", at = @At("TAIL"))
  private void portalix$tick(CallbackInfo ci) {
    PortalServerEvents.tick((MinecraftServer) (Object) this);
  }

  @Inject(method = "stopServer", at = @At("HEAD"))
  private void portalix$stopping(CallbackInfo ci) {
    PortalServerEvents.stopping((MinecraftServer) (Object) this);
  }

  @Inject(method = "stopServer", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/MinecraftServer;onServerExit()V"))
  private void portalix$stopped(CallbackInfo ci) {
    PortalServerEvents.stopped((MinecraftServer) (Object) this);
  }
}
