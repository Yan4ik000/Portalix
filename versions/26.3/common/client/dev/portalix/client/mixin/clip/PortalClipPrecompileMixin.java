package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.gun.model.GunMeshFeatureRenderer;
import dev.portalix.client.portal.clip.PortalClipPipelineCache;
import dev.portalix.client.render.ParticleRenderTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
abstract class PortalClipPrecompileMixin {
  @Inject(method = "apply", at = @At("RETURN"))
  private void portalix$replaceEffectPipelines(CallbackInfo ci) {
    IrisEffectTarget.clearPipelines();
  }

  @ModifyExpressionValue(method = "lambda$reload$1", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/RenderPipelines;optionalPipelines()Ljava/util/List;"))
  private static List<RenderPipeline> portalix$optionalClippedPipelines(List<RenderPipeline> optional) {
    var required = RenderPipelines.requiredPipelines();
    var pipelines = new ArrayList<RenderPipeline>(optional.size() * 2 + required.size());
    pipelines.addAll(optional);
    var terrain = TerrainIntegration.INSTANCE;
    var renderer = Minecraft.getInstance().levelRenderer;
    if (terrain != null && renderer != null) terrain.visitTerrainPipelines(renderer, pipelines::add);
    if (Minecraft.getInstance().options.improvedTransparency().get()) {
      Consumer<OitPipelineSet> add = set -> {
        pipelines.add(set.depthBoundsPipeline());
        pipelines.add(set.transmittancePipeline());
        pipelines.add(set.accumulatePipeline());
      };
      GunMeshFeatureRenderer.visitOit(add);
      ParticleRenderTypes.visitOit(add);
    }
    // In 26.3 several item pipelines share a location. The registry keeps only
    // the last one, but the draw cache looks up both ordinary and clipped items by identity.
    for (var item : List.of(RenderPipelines.ITEM_CUTOUT, RenderPipelines.ITEM_CUTOUT_GLINT,
        RenderPipelines.ITEM_TRANSLUCENT_GLINT))
      if (!required.contains(item) && !pipelines.contains(item)) pipelines.add(item);
    // The old shader cache still draws behind the reload overlay. Replacing a live
    // clipped pipeline here would force it to compile in both caches.
    PortalClipPipelineCache.retainVariantsFor(required, pipelines);
    int ordinaryCount = pipelines.size();
    for (var pipeline : required) portalix$addClipped(pipelines, pipeline);
    for (int i = 0; i < ordinaryCount; i++) portalix$addClipped(pipelines, pipelines.get(i));
    return pipelines;
  }

  @Unique
  private static void portalix$addClipped(List<RenderPipeline> pipelines, RenderPipeline pipeline) {
    var clipped = PortalClipPipelineCache.clipped(pipeline);
    if (clipped != pipeline) pipelines.add(clipped);
  }
}
