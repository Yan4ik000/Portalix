package dev.portalix.client.mixin.scene;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.PortalLevelDraws;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender.ImprovedFogTextures;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher.PreparedFrame;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class PortalLevelRendererMixin {
  @Shadow @Final private LevelTargetBundle targets;
  @Unique private final PortalLevelDraws portalix$draws = new PortalLevelDraws();
  @Unique private RenderPass portalix$weatherPass;

  @WrapMethod(method = "render")
  private void portalix$renderViews(
      GraphicsResourceAllocator resources,
      boolean outline,
      CameraRenderState camera,
      GpuBufferSlice fog,
      boolean consistentDepth,
      Operation<Void> original) {
    portalix$draws.render(resources, camera,
        () -> original.call(resources, outline, camera, fog, consistentDepth));
  }

  @WrapMethod(method = "executeOit")
  private void portalix$renderOit(
      ChunkSectionsToRender terrain, PreparedFrame frame, boolean waterMask, Operation<Void> original) {
    OitRefractionLayers.render(targets, () -> original.call(terrain, frame, waterMask));
  }

  @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V"), allow = 1)
  private void portalix$classicTransparency(
      LevelRenderer renderer, ChunkSectionsToRender terrain, ImprovedFogTextures fog,
      PreparedFrame frame, RenderPass pass, boolean waterMask, Operation<Void> original,
      @Local(name = "renderPass") LocalRef<RenderPass> currentPass) {
    // When the near plane clips the supporting wall, its pixels have no depth. Composite
    // the portal after the sky blit so the sky cannot cover it, but before translucent terrain.
    var continuation = PortalLevelDraws.finishSolid(pass);
    boolean completed = false;
    try {
      original.call(renderer, terrain, fog, frame, continuation == null ? pass : continuation, waterMask);
      completed = true;
    } finally {
      var active = portalix$weatherPass == null ? continuation : portalix$weatherPass;
      portalix$weatherPass = null;
      if (active != null) {
        if (completed) currentPass.set(active);
        else active.close();
      }
    }
  }

  @WrapOperation(method = "executeClassicTransparency", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucentAfterTerrain(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"), allow = 1)
  private void portalix$classicAfterTerrain(
      PreparedFrame frame, RenderPass pass, Operation<Void> original,
      @Local(argsOnly = true) LocalRef<RenderPass> currentPass) {
    original.call(frame, pass);
    portalix$weatherPass = PortalLevelDraws.finishTerrain(pass);
    if (portalix$weatherPass == null) return;
    currentPass.set(portalix$weatherPass);
  }

  @Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOutline(Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V"))
  private void portalix$afterTerrain(CallbackInfo ci) {
    PortalLevelDraws.drawAfterTerrain();
  }
}
