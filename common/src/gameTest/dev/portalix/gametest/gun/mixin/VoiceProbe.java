package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.portal.audio.PortalAudioRouter;
import dev.portalix.client.portal.audio.PortalSoundVoice;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PortalSoundVoice.class, remap = false)
abstract class VoiceProbe {
  @Shadow @Final private int source;
  @Shadow @Final private SoundInstance sound;

  @Inject(method = "update", at = @At("RETURN"))
  private void course$sample(PortalAudioRouter.Playback playback, CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe != null) probe.audio(source, sound, playback);
  }
}
