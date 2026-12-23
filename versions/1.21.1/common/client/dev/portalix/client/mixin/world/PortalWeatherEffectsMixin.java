package dev.portalix.client.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.portal.audio.PortalBlockEffects;
import dev.portalix.client.portal.audio.PortalEffectObservers;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.ParticleViewDistance;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.audio.PortalSoundPropagation.Observer;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class PortalWeatherEffectsMixin {
  @Shadow private int rainSoundTime;
  @Unique private PortalEffectObservers.Sampling portalix$sampling;
  @Unique private Observer portalix$observer;
  @Unique private final Map<List<PortalLink>, Integer> portalix$rainTimes = new HashMap<>();

  @ModifyExpressionValue(
      method =
          "addParticleInternal(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)Lnet/minecraft/client/particle/Particle;",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(DDD)D"))
  private double portalix$particleDistance(
      double distance, @Local(argsOnly = true, ordinal = 0) double x,
      @Local(argsOnly = true, ordinal = 1) double y,
      @Local(argsOnly = true, ordinal = 2) double z) {
    return PortalSceneManager.particleDistance(distance, x, y, z);
  }

  @WrapOperation(
      method =
          "addParticleInternal(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)Lnet/minecraft/client/particle/Particle;",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/particle/ParticleEngine;createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;"))
  private Particle portalix$particleRange(
      ParticleEngine engine,
      ParticleOptions options,
      double x,
      double y,
      double z,
      double dx,
      double dy,
      double dz,
      Operation<Particle> original,
      @Local(argsOnly = true, ordinal = 0) boolean overrideLimiter) {
    if (!PortalBlockEffects.visible(x, y, z)) return null;
    Particle particle = original.call(engine, options, x, y, z, dx, dy, dz);
    if (particle != null)
      ((ParticleViewDistance) particle).portalix$viewDistanceSquared(
          overrideLimiter ? Double.POSITIVE_INFINITY : 1024.0);
    return particle;
  }

  @WrapOperation(method = "tickRain", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 portalix$weatherOrigin(Camera camera, Operation<Vec3> original) {
    return portalix$observer == null ? original.call(camera) : portalix$observer.position();
  }

  @WrapOperation(method = "tickRain", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
  private Biome.Precipitation portalix$weatherSample(Biome biome,
      BlockPos position, Operation<Biome.Precipitation> original) {
    return portalix$sampling == null || portalix$sampling.owns(portalix$observer, position)
        ? original.call(biome, position)
        : Biome.Precipitation.NONE;
  }

  @WrapOperation(method = "tickRain", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
  private void portalix$rainParticle(ClientLevel level, ParticleOptions particle,
      double x, double y, double z, double dx, double dy, double dz, Operation<Void> original) {
    if (portalix$observer == null || portalix$observer.exit() == null
        || PortalAperture.signedDistance(portalix$observer.exit(), new Vec3(x, y, z))
            >= -PortalAperture.PLANE_EPSILON)
      original.call(level, particle, x, y, z, dx, dy, dz);
  }

  @WrapMethod(method = "tickRain")
  private void portalix$weather(Camera camera, Operation<Void> original) {
    var level = Minecraft.getInstance().level;
    var listener = camera.getPosition();
    var sampling = level.getRainLevel(1.0F) <= 0 ? null : PortalEffectObservers.sample(
        level, listener, BlockPos.containing(listener), 10, 10);
    if (sampling == null) {
      portalix$rainTimes.clear();
      original.call(camera);
      return;
    }
    portalix$sampling = sampling;
    portalix$rainTimes.keySet().retainAll(
        sampling.observers().stream().map(Observer::links).collect(Collectors.toSet()));
    int primaryRainTime = rainSoundTime;
    try {
      for (var observer : sampling.observers()) {
        portalix$observer = observer;
        rainSoundTime = observer.exit() == null
            ? primaryRainTime : portalix$rainTimes.getOrDefault(observer.links(), 0);
        original.call(camera);
        if (observer.exit() == null) primaryRainTime = rainSoundTime;
        else portalix$rainTimes.put(observer.links(), rainSoundTime);
      }
    } finally {
      portalix$observer = null;
      portalix$sampling = null;
      rainSoundTime = primaryRainTime;
    }
  }
}
