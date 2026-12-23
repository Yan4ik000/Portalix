package dev.portalix.client.mixin.audio;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEngineExecutor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
abstract class PortalChannelReleaseMixin {
  @Shadow @Final private SoundEngineExecutor executor;

  // 1.21.1 queues Channel.stop after flushing the executor, then destroys the sources
  // on the caller thread. Serialize release with those stops before library cleanup.
  @WrapOperation(
      method = "stopAll",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/ChannelAccess;clear()V"))
  private void portalix$releaseChannels(ChannelAccess channels, Operation<Void> original) {
    executor.executeBlocking(() -> original.call(channels));
  }
}
