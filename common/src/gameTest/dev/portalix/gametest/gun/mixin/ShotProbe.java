package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.particle.GunShotEffects;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.gun.PortalImpactPayload;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GunShotEffects.class, remap = false)
abstract class ShotProbe {
  @Shadow @Final private Consumer<Vec3> missResponse;

  @Inject(method = "onShotFired", at = @At("RETURN"))
  private void course$shot(GunShotPayload shot, CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe == null) return;
    probe.shots.add(shot);
    if (probe.beam) probe.indicatorMask = shot.orange() ? 2 : 1;
  }

  @Inject(method = "onPortalImpact", at = @At("HEAD"), cancellable = true)
  private void course$impact(PortalImpactPayload hit, CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe == null) return;
    if (probe.response == GunProbe.Response.REJECT) {
      if (!hit.placed()) missResponse.accept(hit.position());
      ci.cancel();
    } else probe.impacts.add(hit);
  }
}
