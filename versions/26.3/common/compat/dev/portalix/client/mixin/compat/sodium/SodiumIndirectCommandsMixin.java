package dev.portalix.client.mixin.compat.sodium;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.portalix.client.compat.sodium.SodiumIndirectCommands;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.VKIndirectDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkDrawIndexedIndirectCommand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = VKIndirectDrawBatch.class, remap = false)
abstract class SodiumIndirectCommandsMixin implements SodiumIndirectCommands.Batch {
  @Shadow @Final private long pCommands;
  @Unique private GpuBufferSlice portalix$commands;

  @Inject(method = "prepare", at = @At("HEAD"), cancellable = true)
  private void portalix$collectCommands(DrawContext context, CallbackInfo ci) {
    portalix$commands = null;
    if (context instanceof SodiumIndirectCommands commands) {
      commands.add(this);
      ci.cancel();
    }
  }

  @Override
  public int portalix$commandBytes() {
    return Math.multiplyExact(((MultiDrawBatch) (Object) this).size, VkDrawIndexedIndirectCommand.SIZEOF);
  }

  @Override
  public void portalix$writeCommands(long destination, GpuBufferSlice slice) {
    MemoryUtil.memCopy(pCommands, destination, slice.length());
    portalix$commands = slice;
  }

  @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
  private void portalix$drawCommands(DrawContext context, CallbackInfo ci) {
    if (portalix$commands == null) return;
    context.getPass().drawIndexedIndirect(portalix$commands, ((MultiDrawBatch) (Object) this).size);
    ci.cancel();
  }
}
