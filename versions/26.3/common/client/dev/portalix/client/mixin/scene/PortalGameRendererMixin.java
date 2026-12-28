package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.gun.model.GunMeshFeatureRenderer;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.render.PortalHandRenderer;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class PortalGameRendererMixin {
  @Inject(method = "extract", at = @At("HEAD"))
  private void portalix$beginFrame(DeltaTracker delta, boolean advance, CallbackInfo ci) {
    long now = System.nanoTime();
    var client = Minecraft.getInstance();
    var mode = client.options.enableVsync().get() ? client.getWindow().getActiveVideoMode() : null;
    int refreshRate = mode == null ? 0 : Math.round(mode.getRefreshRate());
    PortalFrameTerrainBudget.beginFrame(client, now, refreshRate);
    if (client.level != null) PortalixClient.beginRenderFrame();
  }

  @WrapMethod(method = "renderItemInHand")
  private void portalix$cameraLocalHand(
      CameraRenderState camera, PlayerRenderState player, GpuTextureView depth, Operation<Void> original) {
    PortalHandRenderer.render(player, () -> original.call(camera, player, depth));
  }

  @ModifyExpressionValue(
      method = "renderLevel",
      at =
          @At(
              value = "INVOKE",
              target = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;pose()Lorg/joml/Matrix4f;"),
      allow = 1)
  private Matrix4f portalix$cameraBob(Matrix4f bob) {
    return PortalCameraController.currentView() == null
        ? bob
        : new Matrix4f(bob).setTranslation(0, 0, 0);
  }

  @WrapOperation(
      method = "extract",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/extract/LevelExtractor;extract(Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/Camera;F)V"))
  private void portalix$extract(
      LevelExtractor extractor,
      DeltaTracker delta,
      Camera camera,
      float partialTick,
      Operation<Void> original) {
    GameRenderer self = (GameRenderer) (Object) this;
    PortalSceneFrame.extract(
        delta, camera, self.gameRenderState().levelRenderState.cameraRenderState);
    original.call(extractor, delta, camera, partialTick);
  }

  @WrapOperation(
      method = "renderLevel",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"),
      allow = 1)
  private GpuBufferSlice portalix$projection(
      ProjectionMatrixBuffer buffer,
      Matrix4f matrix,
      Operation<GpuBufferSlice> original) {
    PortalSceneManager.renderProjection(matrix);
    return original.call(buffer, matrix);
  }

  @Inject(method = "mainRenderTarget", at = @At("HEAD"), cancellable = true)
  private void portalix$target(CallbackInfoReturnable<RenderTarget> cir) {
    RenderTarget target = PortalSceneManager.target();
    if (target != null) cir.setReturnValue(target);
  }

  @Inject(method = "mainCamera", at = @At("HEAD"), cancellable = true)
  private void portalix$camera(CallbackInfoReturnable<Camera> cir) {
    Camera camera = PortalSceneManager.camera();
    if (camera != null) cir.setReturnValue(camera);
  }

  @Inject(
      method = {"lightmap", "levelLightmap"},
      at = @At("HEAD"),
      cancellable = true)
  private void portalix$lightmap(CallbackInfoReturnable<GpuTextureView> cir) {
    var lightmap = PortalSceneFrame.lightmap();
    if (lightmap != null) cir.setReturnValue(lightmap.getTextureView());
  }

  @Inject(
      method = {"resetData", "close"},
      at = @At("HEAD"))
  private void portalix$clear(CallbackInfo ci) {
    PortalSceneManager.clear();
  }

  @Inject(method = "render", at = @At("TAIL"))
  private void portalix$clipFrame(CallbackInfo ci) {
    if (Minecraft.getInstance().level != null) PortalixClient.shotEffects().endFrame();
    PortalEntityScenes.endFrame();
    PortalClipping.endFrame();
    PortalSurfaceRenderer.endFrame();
    GunMeshFeatureRenderer.endFrame();
    PortalFrameTerrainBudget.endFrame();
  }

  @Inject(method = "close", at = @At("TAIL"))
  private void portalix$clipClose(CallbackInfo ci) {
    PortalClipping.close();
  }
}
