package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.portal.PortalMousePicking;
import dev.portalix.client.portal.entity.PortalEntityRenderHooks;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.state.ParticlesRenderState;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class PortalLevelExtractorMixin {
  @WrapOperation(method = "extractEntity", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"),
      require = 1, allow = 1)
  private EntityRenderState portalix$worldState(EntityRenderDispatcher dispatcher, Entity entity,
      float partial, Operation<EntityRenderState> original) {
    return PortalEntityScenes.extractWorld(dispatcher, entity, partial, original);
  }

  @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"))
  private boolean portalix$deferParts(EntityRenderDispatcher dispatcher, Entity entity,
      Frustum frustum, double x, double y, double z, Operation<Boolean> original) {
    return !PortalEntityScenes.isManaged(entity) && original.call(dispatcher, entity, frustum, x, y, z);
  }

  @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/Entity;hasIndirectPassenger(Lnet/minecraft/world/entity/Entity;)Z"))
  private boolean portalix$deferPassengerParts(Entity entity, Entity passenger, Operation<Boolean> original) {
    return !PortalEntityScenes.isManaged(entity) && original.call(entity, passenger);
  }

  @ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;)Z"))
  private boolean portalix$carriedSection(boolean visible, @Local Entity entity) {
    // The predicted model can be at the exit while the tracked section is still at the entrance.
    return visible || entity instanceof CarriedBlock;
  }

  @ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;shouldShowEntityOutlines()Z"), require = 1, allow = 1)
  private boolean portalix$captureOutlineMode(boolean enabled, @Share("showOutlines") LocalBooleanRef showOutlines) {
    showOutlines.set(enabled);
    return enabled;
  }

  @Inject(method = "extractVisibleEntities", at = @At("TAIL"))
  private void portalix$entityParts(Camera camera, Frustum frustum, DeltaTracker delta,
      LevelRenderState output, CallbackInfo ci, @Share("showOutlines") LocalBooleanRef showOutlines) {
    PortalEntityRenderHooks.extractParts(frustum, delta, output, showOutlines.get());
  }

  @Inject(method = "extractBlockOutline", at = @At("HEAD"), cancellable = true)
  private void portalix$outlineSpace(Camera camera, LevelRenderState state, CallbackInfo ci) {
    if (!PortalMousePicking.outlineIn(PortalSceneManager.path())) {
      state.blockOutlineRenderState = null;
      ci.cancel();
    }
  }

  @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;extractVisibleEntities(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/renderer/state/LevelRenderState;)V"))
  private Frustum portalix$entityWindow(Frustum ordinary) {
    return PortalSceneManager.entityFrustum(ordinary);
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/particle/ParticleEngine;extract(Lnet/minecraft/client/renderer/state/ParticlesRenderState;Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/Camera;F)V"))
  private void portalix$retainParticleGroups(ParticleEngine engine, ParticlesRenderState particles,
      Frustum frustum, Camera camera, float partial, Operation<Void> original) {
    original.call(engine, particles, frustum, camera, partial);
    PortalSceneFrame.retainExtractedParticles(particles);
  }

  @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
  private void portalix$reload(ResourceManager resources, CallbackInfo ci) {
    PortalSceneManager.clear();
  }
}
