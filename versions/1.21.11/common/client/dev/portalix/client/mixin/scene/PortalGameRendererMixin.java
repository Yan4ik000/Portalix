package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.SceneFogAccess;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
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
import dev.portalix.portal.traversal.PortalEntityCollisions;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class PortalGameRendererMixin {
  @Shadow @Final private FogRenderer fogRenderer;
  @Shadow public abstract float getDepthFar();
  @Unique private final PortalCameraRenderState portalix$primaryCamera = new PortalCameraRenderState();

  @Inject(method = "render", at = @At("HEAD"))
  private void portalix$beginFrame(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
    var client = Minecraft.getInstance();
    int refreshRate = client.options.enableVsync().get() ? client.getWindow().getRefreshRate() : 0;
    PortalFrameTerrainBudget.beginFrame(client, System.nanoTime(), refreshRate);
    if (client.level != null) PortalixClient.beginRenderFrame();
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/fog/FogRenderer;setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lorg/joml/Vector4f;"))
  private Vector4f portalix$cameraFog(FogRenderer renderer, Camera camera, int distance,
      DeltaTracker delta, float darkening, ClientLevel level, Operation<Vector4f> original) {
    PortalClipping.prepareFrame(camera.position());
    PortalViewHorizon.beginFrame(delta);
    double radius = PortalSceneManager.fogRadius(distance);
    return original.call(renderer, camera, (int) Math.ceil(radius), delta, darkening, level);
  }

  @WrapMethod(method = "renderItemInHand")
  private void portalix$cameraLocalHand(float partial, boolean sleeping, Matrix4f rotation,
      Operation<Void> original) {
    PortalClipping.without(() -> original.call(partial, sleeping, rotation));
  }

  @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;getPackedLightCoords(Lnet/minecraft/world/entity/Entity;F)I"))
  private int portalix$handLight(EntityRenderDispatcher dispatcher, Entity entity, float partial,
      Operation<Integer> original) {
    if (!PortalCameraController.active() && PortalEntityCollisions.intersectingPortal(entity) == null)
      return original.call(dispatcher, entity, partial);
    var view = PortalCameraController.currentView();
    if (view == null) return original.call(dispatcher, entity, partial);
    var renderer = (EntityRendererAccessor) dispatcher.getRenderer(entity);
    var probe = BlockPos.containing(view.position());
    return LightTexture.pack(renderer.portalix$blockLight(entity, probe), renderer.portalix$skyLight(entity, probe));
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
        PortalNearPlane.distance(camera, near, far, (float) Math.toDegrees(fov), aspect), far);
  }

  @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
      target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(F)Lorg/joml/Matrix4f;"))
  private Matrix4f portalix$captureRenderNearPlane(Matrix4f projection,
      @Share("renderNearPlane") LocalFloatRef near) {
    near.set(projection.perspectiveNear());
    return projection;
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/PerspectiveProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"), allow = 1)
  private GpuBufferSlice portalix$projection(PerspectiveProjectionMatrixBuffer buffer, Matrix4f matrix,
      Operation<GpuBufferSlice> original) {
    PortalSceneManager.renderProjection(matrix);
    return original.call(buffer, matrix);
  }

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
  private void portalix$preparePrimary(LevelRenderer renderer, GraphicsResourceAllocator resources,
      DeltaTracker delta, boolean outline, Camera camera, Matrix4f modelView, Matrix4f projection,
      Matrix4f cullingProjection, GpuBufferSlice fog, Vector4f fogColor, boolean sky,
      Operation<Void> original, @Share("renderNearPlane") LocalFloatRef near) {
    portalix$primaryCamera.capture(camera, projection, modelView, near.get(),
        getDepthFar(), ((SceneFogAccess) fogRenderer).portalix$fogData(), fogColor);
    PortalSceneFrame.preparePrimary(camera, portalix$primaryCamera);
    original.call(renderer, resources, delta, outline, camera, modelView, projection, cullingProjection,
        fog, fogColor, sky);
  }

  @Inject(method = "getMainCamera", at = @At("HEAD"), cancellable = true)
  private void portalix$camera(CallbackInfoReturnable<Camera> ci) {
    var camera = PortalSceneManager.camera();
    if (camera != null) ci.setReturnValue(camera);
  }

  @Inject(method = "lightTexture", at = @At("HEAD"), cancellable = true)
  private void portalix$lightmap(CallbackInfoReturnable<LightTexture> ci) {
    var lightmap = PortalSceneFrame.lightmap();
    if (lightmap != null) ci.setReturnValue(lightmap);
  }

  @Inject(method = "setLevel", at = @At("RETURN"))
  private void portalix$releaseWorld(ClientLevel level, CallbackInfo ci) {
    if (level != null) return;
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
    PortalClipping.close();
  }
}
