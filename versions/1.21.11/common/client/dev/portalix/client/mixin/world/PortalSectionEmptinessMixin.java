package dev.portalix.client.mixin.world;

import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import net.minecraft.client.multiplayer.ClientChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
abstract class PortalSectionEmptinessMixin implements MinecraftPortalChunks.Access {
  @Inject(method = "onSectionEmptinessChanged", at = @At("TAIL"))
  private void portalix$section(int x, int y, int z, boolean empty, CallbackInfo ci) {
    portalix$chunks().sectionChanged(x, y, z, empty);
  }
}
