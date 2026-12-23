package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.minecraft.MinecraftSceneRenderer;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.portal.PortalMousePicking;
import dev.portalix.client.portal.scene.PortalAtmosphere;
import dev.portalix.client.portal.scene.PortalSceneCamera;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.PortalRenderQueue;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class PortalLevelRendererMixin {
  @Unique private PortalRenderQueue portalix$queue;

  @Inject(method = {"createStars", "createLightSky", "createDarkSky"}, at = @At("HEAD"), cancellable = true)
  private void portalix$borrowSky(CallbackInfo ci) {
    if ((Object) this instanceof MinecraftSceneRenderer.ViewRenderer) ci.cancel();
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/multiplayer/ClientLevel;pollLightUpdates()V"))
  private void portalix$pollLightUpdates(ClientLevel level, Operation<Void> original) {
    if (!PortalSceneManager.isPortalView()) original.call(level);
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;runLightUpdates()I"))
  private int portalix$runLightUpdates(LevelLightEngine engine, Operation<Integer> original) {
    return PortalSceneManager.isPortalView() ? 0 : original.call(engine);
  }

  @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/Camera;getPosition()Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 portalix$skyPosition(Vec3 eye, @Local(argsOnly = true) Camera camera) {
    return camera instanceof PortalSceneCamera view ? view.environmentPosition() : eye;
  }

  // The sky callback and terrain share the same whole-chunk input on 1.21.1.
  @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/GameRenderer;getRenderDistance()F"))
  private float portalix$fogDistance(float distance) {
    return PortalSceneManager.adjustingTerrainDistance() ? PortalSceneManager.terrainRadius() * 16 : distance;
  }

  // Wrap only the level's call. Sodium also calls setupFog with its own cloud range.
  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/FogRenderer;setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V"))
  private void portalix$terrainFog(Camera camera, FogRenderer.FogMode mode,
      float distance, boolean thickFog, float partialTick, Operation<Void> original) {
    original.call(camera, mode, distance, thickFog, partialTick);
    if (mode != FogRenderer.FogMode.FOG_TERRAIN || !PortalSceneManager.adjustingTerrainDistance()) return;
    var eye = camera.getPosition();
    // 1.21.1 exposes one range. Only the distance cylinder follows the fractional horizon.
    if (RenderSystem.getShaderFogShape() == FogShape.CYLINDER && camera.getFluidInCamera() == FogType.NONE) {
      var fog = PortalAtmosphere.at(eye);
      RenderSystem.setShaderFogStart(fog.position(RenderSystem.getShaderFogStart()));
      RenderSystem.setShaderFogEnd(fog.position(RenderSystem.getShaderFogEnd()));
    } else if (camera instanceof PortalSceneCamera view) {
      float airBeforeExit = (float) eye.distanceTo(view.environmentPosition());
      RenderSystem.setShaderFogStart(RenderSystem.getShaderFogStart() + airBeforeExit);
      RenderSystem.setShaderFogEnd(RenderSystem.getShaderFogEnd() + airBeforeExit);
    }
  }

  @Inject(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"))
  private void portalix$beforeEntities(DeltaTracker delta, boolean outline, Camera camera,
      GameRenderer game, LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
    portalix$queue = GunRenderEvents.collect(camera,
        PortalSceneManager.entityFrustum(((LevelRendererAccessor) this).portalix$frustum()));
    portalix$queue.draw(Phase.BEFORE_ENTITIES);
  }

  @Inject(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/RenderType;translucent()Lnet/minecraft/client/renderer/RenderType;"))
  private void portalix$beforeTranslucent(CallbackInfo ci) {
    portalix$queue.draw(Phase.SOLID);
  }

  @Inject(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/Options;getCloudsType()Lnet/minecraft/client/CloudStatus;"))
  private void portalix$afterTerrain(CallbackInfo ci) {
    portalix$queue.draw(Phase.AFTER_TERRAIN);
    portalix$queue.draw(Phase.TRANSLUCENT_CUSTOM_GEOMETRY);
  }

  @WrapOperation(method = "doEntityOutline", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen(IIZ)V"))
  private void portalix$blitOutline(RenderTarget outlines, int width, int height,
      boolean disableBlend, Operation<Void> original) {
    var target = PortalSceneManager.target();
    if (target != null) {
      width = target.width;
      height = target.height;
    }
    original.call(outlines, width, height, disableBlend);
  }

  @WrapMethod(method = "renderLevel")
  private void portalix$renderWithShaders(DeltaTracker delta, boolean outline, Camera camera,
      GameRenderer game, LightTexture light, Matrix4f view, Matrix4f projection, Operation<Void> original) {
    boolean drawOutline = outline && PortalMousePicking.outlineIn(PortalSceneManager.path());
    var shaders = ShaderBackend.INSTANCE;
    try {
      if (shaders == null) original.call(delta, drawOutline, camera, game, light, view, projection);
      else shaders.renderLevel(() -> original.call(delta, drawOutline, camera, game, light, view, projection));
    } finally {
      if (portalix$queue != null) portalix$queue.close();
      portalix$queue = null;
    }
  }
}
