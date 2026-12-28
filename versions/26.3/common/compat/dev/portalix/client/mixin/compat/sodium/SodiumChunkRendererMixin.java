package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumIndirectCommands;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gpu.device.context.DrawContext;
import net.caffeinemc.mods.sodium.client.gpu.device.context.VKIndirectContext;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class SodiumChunkRendererMixin {
  @Shadow @Final private DrawContext drawContext;
  @Unique private final SodiumIndirectCommands portalix$commands = new SodiumIndirectCommands();

  // Iris prepares its shadow batches after preparing the color batches for the same view.
  @Unique private final boolean[] portalix$shadowLayers = new boolean[DefaultTerrainRenderPasses.ALL.length];

  @ModifyExpressionValue(
      method = {"prepare", "render"},
      at = @At(value = "FIELD", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;shouldDraw:[Z"),
      require = 2, allow = 2)
  private boolean[] portalix$preparedLayers(boolean[] layers) {
    return IrisShaders.shadowPass() ? portalix$shadowLayers : layers;
  }

  @WrapMethod(method = "prepare")
  private void portalix$prepare(
      ChunkRenderListIterable lists, CameraTransform camera, boolean indexed, Operation<Void> original) {
    boolean portal = PortalSceneManager.isPortalView() && !IrisShaders.shadowPass();
    if (indexed && portal) SodiumPortalIndices.prepare(lists, camera);
    if (portal && drawContext instanceof VKIndirectContext)
      portalix$commands.prepare(() -> original.call(lists, camera, indexed));
    else original.call(lists, camera, indexed);
  }

  @ModifyExpressionValue(method = "prepare", at = @At(value = "FIELD", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;drawContext:Lnet/caffeinemc/mods/sodium/client/gpu/device/context/DrawContext;"))
  private DrawContext portalix$collectCommands(DrawContext original) {
    return original == drawContext && original instanceof VKIndirectContext
        && PortalSceneManager.isPortalView() && !IrisShaders.shadowPass() ? portalix$commands : original;
  }

  @ModifyArg(
      method = "fillCommandBuffer",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/caffeinemc/mods/sodium/client/render/chunk/data/SectionRenderDataStorage;getDataPointer(I)J"))
  private static int portalix$sectionIndex(int index, @Share("sectionIndex") LocalIntRef sectionIndex) {
    sectionIndex.set(index);
    return index;
  }

  @WrapOperation(
      method = "fillCommandBuffer",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;addLocalIndexedDrawCommands(Lnet/caffeinemc/mods/sodium/client/gpu/device/batch/MultiDrawBatch;JI)V"))
  private static void portalix$indices(
      MultiDrawBatch batch,
      long data,
      int mask,
      Operation<Void> original,
      @Local(argsOnly = true) RenderRegion region,
      @Share("sectionIndex") LocalIntRef sectionIndex) {
    long offset = PortalSceneManager.isPortalView() && !IrisShaders.shadowPass()
        ? SodiumPortalIndices.offset(region, sectionIndex.get()) : -1;
    if (offset < 0) {
      original.call(batch, data, mask);
      return;
    }
    long previous = SectionRenderDataUnsafe.getBaseElement(data);
    SectionRenderDataUnsafe.setLocalBaseElement(data, offset);
    try {
      original.call(batch, data, mask);
    } finally {
      SectionRenderDataUnsafe.setLocalBaseElement(data, previous);
    }
  }
}
