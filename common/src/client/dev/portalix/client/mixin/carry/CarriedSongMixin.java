package dev.portalix.client.mixin.carry;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.carry.CarriedSong;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundBufferLibrary.class)
abstract class CarriedSongMixin {
  @ModifyReturnValue(method = "getStream", at = @At("RETURN"))
  private CompletableFuture<AudioStream> portalix$resumeSong(CompletableFuture<AudioStream> stream) {
    return CarriedSong.position(stream);
  }
}
