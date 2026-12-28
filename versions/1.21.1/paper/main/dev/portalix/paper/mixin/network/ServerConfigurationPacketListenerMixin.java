package dev.portalix.paper.mixin.network;

import dev.portalix.paper.network.PaperConnection;
import dev.portalix.paper.network.PaperHandshake;
import java.util.Queue;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationPacketListenerImpl.class)
abstract class ServerConfigurationPacketListenerMixin implements PaperHandshake.Listener {
  @Shadow @Final private Queue<ConfigurationTask> configurationTasks;

  @Invoker("finishCurrentTask")
  public abstract void portalix$finish(ConfigurationTask.Type task);

  // The vanilla registry task sends tags containing numeric IDs. It must not
  // start until the client has applied the server's ID order.
  @Inject(method = "startConfiguration", at = @At("HEAD"))
  private void portalix$configure(CallbackInfo ci) {
    var listener = (ServerConfigurationPacketListenerImpl) (Object) this;
    var handshake = ((PaperConnection) listener.connection).portalix$handshake();
    handshake.advertise(listener);
    configurationTasks.add(handshake);
  }

  // Paper 1.21.1 has no returnToWorld. Later versions also use it to resume play
  // without running startConfiguration. Fabric needs channels for each new play listener.
  @Inject(method = "returnToWorld", at = @At("HEAD"), require = 0)
  private void portalix$resumePlay(CallbackInfo ci) {
    var listener = (ServerConfigurationPacketListenerImpl) (Object) this;
    var handshake = ((PaperConnection) listener.connection).portalix$handshake();
    if (!configurationTasks.contains(handshake)) PaperHandshake.registerPlayChannels(listener);
  }
}
