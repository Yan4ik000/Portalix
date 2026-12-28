package dev.portalix.gametest.gun.mixin;

import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.gametest.gun.DedicatedTerrain;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PortalViewReadiness.class, remap = false)
abstract class TerrainProbe {
  @Inject(method = "tick", at = @At("HEAD"))
  private static void course$arrival(Minecraft client, CallbackInfo ci) {
    DedicatedTerrain.tick(client);
  }

  // A column can be removed and reloaded between rendered frames.
  @Inject(method = "chunkForgotten", at = @At("HEAD"))
  private static void course$forgotten(ChunkPos pos, CallbackInfo ci) {
    DedicatedTerrain.forgotten(pos);
  }
}
