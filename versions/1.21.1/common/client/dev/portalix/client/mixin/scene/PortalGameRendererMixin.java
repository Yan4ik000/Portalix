package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.camera.PortalNearPlane;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.scene.PortalViewHorizon;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.client.render.PortalShader;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class PortalGameRendererMixin {
  @Shadow public abstract float getDepthFar();
  @Unique private final PortalCameraRenderState portalix$primaryCamera = new PortalCameraRenderState();

  @Inject(method = "render", at = @At("HEAD"))
  private void portalix$beginFrame(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
    var client = Minecraft.getInstance();
    int refreshRate = client.options.enableVsync().get() ? client.getWindow().getRefreshRate() : 0;
    PortalFrameTerrainBudget.beginFrame(client, System.nanoTime(), refreshRate);
    if (client.level != null) PortalixClient.beginRenderFrame();
  }

  @WrapMethod(method = "renderItemInHand")
  private void portalix$cameraLocalHand(Camera camera, float partial, Matrix4f rotation,
      Operation<Void> original) {
    PortalClipping.without(() -> original.call(camera, partial, rotation));
  }

  @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;pose()Lorg/joml/Matrix4f;"), allow = 1)
  private Matrix4f portalix$cameraBob(Matrix4f bob) {
    return PortalCameraController.currentView() == null ? bob : new Matrix4f(bob).setTranslation(0, 0, 0);
  }

  @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;", remap = false), allow = 1)
  private Matrix4f portalix$irisCameraBob(Matrix4f view) {
    // Iris moves bobbing from projection to model-view. The camera has already
    // crossed using this displacement, so only the rotation belongs in the view.
    if (IrisShaders.active() && PortalCameraController.currentView() != null)
      view.setTranslation(0, 0, 0);
    return view;
  }

  @Inject(method = "getDepthFar", at = @At("RETURN"), cancellable = true)
  private void portalix$portalFarPlane(CallbackInfoReturnable<Float> ci) {
    var view = PortalCameraController.currentView();
    if (view == null || view.spacePath().isEmpty()) return;
    var client = Minecraft.getInstance();
    var link = view.spacePath().getLast();
    int radius = PortalixClient.portalPreviewRadius(link, client.options.getEffectiveRenderDistance());
    ci.setReturnValue(PortalViewHorizon.farPlane(link.exit().endpoint(), view.position(), radius, ci.getReturnValueF()));
  }

  @WrapOperation(method = "getProjectionMatrix", at = @At(value = "INVOKE",
      target = "Lorg/joml/Matrix4f;perspective(FFFF)Lorg/joml/Matrix4f;"))
  private Matrix4f portalix$nearPlane(Matrix4f matrix, float fov, float aspect, float near,
      float far, Operation<Matrix4f> original) {
    var camera = ((GameRenderer) (Object) this).getMainCamera();
    return original.call(matrix, fov, aspect,
        PortalNearPlane.distance(camera, near, far, (float) Math.toDegrees(fov), aspect, false), far);
  }

  @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
      target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;"))
  private Matrix4f portalix$captureRenderNearPlane(Matrix4f projection,
      @Share("renderNearPlane") LocalFloatRef near) {
    near.set(projection.perspectiveNear());
    return projection;
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
  private void portalix$preparePrimary(LevelRenderer renderer, DeltaTracker delta, boolean outline,
      Camera camera, GameRenderer game, LightTexture light, Matrix4f modelView, Matrix4f projection,
      Operation<Void> original, @Share("renderNearPlane") LocalFloatRef near) {
    PortalClipping.prepareFrame(camera.getPosition());
    portalix$primaryCamera.capture(camera, projection, modelView, near.get(), getDepthFar());
    PortalSceneFrame.preparePrimary(camera, portalix$primaryCamera);
    PortalSceneFrame.render(delta, ((LevelRendererAccessor) renderer).portalix$frustum());
    original.call(renderer, delta, outline, camera, game, light, modelView, projection);
  }

  @Inject(method = "getMainCamera", at = @At("HEAD"), cancellable = true)
  private void portalix$camera(CallbackInfoReturnable<Camera> ci) {
    // Section workers also call getMainCamera when testing whether neighbours are required.
    if (!RenderSystem.isOnRenderThread()) return;
    var camera = PortalSceneManager.camera();
    if (camera != null) ci.setReturnValue(camera);
  }

  @Inject(method = "resetData", at = @At("HEAD"))
  private void portalix$releaseWorld(CallbackInfo ci) {
    PortalCameraController.reset();
    PortalSceneManager.clear();
  }

  @Inject(method = "close", at = @At("HEAD"))
  private void portalix$releaseScenes(CallbackInfo ci) {
    PortalSceneManager.clear();
  }

  @Inject(method = "render", at = @At("TAIL"))
  private void portalix$clipFrame(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
    if (Minecraft.getInstance().level != null) PortalixClient.shotEffects().endFrame();
    PortalEntityScenes.endFrame();
    PortalClipping.endFrame();
    PortalSurfaceRenderer.endFrame();
    PortalFrameTerrainBudget.endFrame();
  }

  @Inject(method = "close", at = @At("TAIL"))
  private void portalix$clipClose(CallbackInfo ci) {
    PortalShader.clear();
    PortalClipping.close();
  }
}
