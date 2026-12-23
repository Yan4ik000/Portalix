package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexBuffer;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalTerrainBufferAccess;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class TerrainPortalIndicesMixin implements PortalTranslucentIndices.Access {
  @Unique private final PortalTranslucentIndices portalix$indices = new PortalTranslucentIndices();

  @Override
  public PortalTranslucentIndices portalix$indices() {
    return portalix$indices;
  }

  @WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;resortTransparency(Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;)Z"))
  private boolean portalix$primarySort(RenderSection section, RenderType type,
      SectionRenderDispatcher dispatcher, Operation<Boolean> original) {
    if (PortalSceneManager.isPortalView()) return false;
    // The imminent draw installs the right order for every arriving section. Do
    // not also enqueue a redundant sort or consume a neighbouring section's slot.
    if (((PortalTerrainBufferAccess) section.getBuffer(type)).portalix$needsPrimaryOrder()) return false;
    return original.call(section, type, dispatcher);
  }

  @WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;draw()V"))
  private void portalix$viewSort(VertexBuffer buffer, Operation<Void> original,
      @Local(argsOnly = true) RenderType type, @Local RenderSection section) {
    if (type == RenderType.translucent()) {
      var terrain = (PortalTerrainBufferAccess) buffer;
      if (PortalSceneManager.isPortalView()) {
        var state = ((TerrainCompiledMeshMixin) section.getCompiled()).portalix$sortState();
        if (state != null && state.centroids().length > 1) {
          portalix$indices.draw(terrain, state, PortalSceneManager.camera().getPosition(),
              section.getOrigin(), () -> original.call(buffer));
          return;
        }
      } else if (terrain.portalix$needsPrimaryOrder()) {
        var state = ((TerrainCompiledMeshMixin) section.getCompiled()).portalix$sortState();
        portalix$indices.install(terrain, state, PortalSceneFrame.primaryState().pos, section.getOrigin());
      }
    }
    original.call(buffer);
  }

  @Inject(method = "renderLevel", at = @At("RETURN"))
  private void portalix$retireIndices(CallbackInfo ci) {
    portalix$indices.finish(PortalSceneManager.isPortalView());
  }

  @Inject(method = {"close", "setLevel", "allChanged"}, at = @At("HEAD"))
  private void portalix$closeIndices(CallbackInfo ci) {
    portalix$indices.close();
  }
}
