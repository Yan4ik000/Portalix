package dev.portalix.client.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.audio.PortalBlockEffects;
import dev.portalix.client.portal.audio.PortalEffectObservers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class PortalClientWorldEffectsMixin {
  @Shadow protected abstract Block getMarkerParticleTarget();

  // Weather and unrelated particle spawns may run concurrently with a remote block tick.
  @Unique private final ThreadLocal<PortalEffectObservers.Animation> portalix$animation = new ThreadLocal<>();

  @WrapMethod(method = "animateTick")
  private void portalix$animate(int x, int y, int z, Operation<Void> original) {
    var level = (ClientLevel) (Object) this;
    var camera = MinecraftRenderAccess.camera(Minecraft.getInstance());
    var animation = PortalEffectObservers.animation(level, camera.getPosition(), new BlockPos(x, y, z));
    if (animation != null && animation.filtersLocal()) {
      portalix$animation.set(animation);
      try {
        original.call(x, y, z);
      } finally {
        portalix$animation.remove();
      }
    } else {
      original.call(x, y, z);
    }
    if (animation == null) return;
    PortalBlockEffects.animateRemote(level, animation, getMarkerParticleTarget());
  }

  @Inject(
      method = "doAnimateTick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
      cancellable = true)
  private void portalix$localBlockTick(
      int x,
      int y,
      int z,
      int radius,
      RandomSource random,
      Block marker,
      BlockPos.MutableBlockPos pos,
      CallbackInfo callback) {
    var animation = portalix$animation.get();
    if (animation != null && !animation.ownsLocal(pos, radius)) callback.cancel();
  }
}
