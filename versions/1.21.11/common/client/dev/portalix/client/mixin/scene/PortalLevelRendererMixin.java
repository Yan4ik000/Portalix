package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.portal.scene.PortalSceneCamera;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.PortalRenderQueue;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class PortalLevelRendererMixin {
  @Shadow @Final private RenderBuffers renderBuffers;

  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;prepareCullFrustum(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/client/renderer/culling/Frustum;"))
  private Frustum portalix$prepareView(LevelRenderer renderer, Matrix4f modelView, Matrix4f cullingProjection,
      Vec3 position, Operation<Frustum> original, @Local(argsOnly = true) Camera camera,
      @Local(argsOnly = true) DeltaTracker delta) {
    if (camera instanceof PortalSceneCamera view) return view.getCullFrustum();
    var frustum = original.call(renderer, modelView, cullingProjection, position);
    PortalSceneFrame.extract(delta, frustum);
    return frustum;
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

  @Inject(method = "renderLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/LevelRenderer;compileSections(Lnet/minecraft/client/Camera;)V"))
  private void portalix$renderViews(GraphicsResourceAllocator resources, DeltaTracker delta,
      boolean outline, Camera camera, Matrix4f modelView, Matrix4f projection, Matrix4f culling,
      GpuBufferSlice fog, Vector4f fogColor, boolean sky, CallbackInfo ci) {
    if (!PortalSceneManager.isPortalView()) PortalSceneManager.render(delta, modelView, true);
  }

  @Inject(method = "*", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V",
      ordinal = 2, shift = At.Shift.AFTER))
  private void portalix$afterTerrain(CallbackInfo ci) {
    var storage = ((LevelRendererAccessor) this).portalix$submitNodeStorage();
    PortalRenderQueue.drawPhase(storage, renderBuffers.bufferSource(), Phase.AFTER_TERRAIN);
  }

  @WrapMethod(method = "renderLevel")
  private void portalix$renderWithShaders(GraphicsResourceAllocator resources, DeltaTracker delta,
      boolean outline, Camera camera, Matrix4f modelView, Matrix4f projection, Matrix4f culling,
      GpuBufferSlice fog, Vector4f fogColor, boolean sky, Operation<Void> original) {
    var shaders = ShaderBackend.INSTANCE;
    if (shaders == null) original.call(resources, delta, outline, camera, modelView, projection, culling, fog, fogColor, sky);
    else shaders.renderLevel(() -> original.call(resources, delta, outline, camera, modelView, projection, culling, fog, fogColor, sky));
  }
}
