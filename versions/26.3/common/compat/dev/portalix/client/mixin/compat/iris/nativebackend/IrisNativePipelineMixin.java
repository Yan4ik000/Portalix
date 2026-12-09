package dev.portalix.client.mixin.compat.iris.nativebackend;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.iris.IrisPipelineHistory;
import dev.portalix.client.compat.iris.IrisPortalComposite;
import dev.portalix.client.compat.iris.IrisScene;
import dev.portalix.client.compat.iris.IrisNativeBackend;
import dev.portalix.client.compat.iris.IrisStorageHistory;
import dev.portalix.client.compat.iris.IrisTargetHistory;
import dev.portalix.client.compat.iris.IrisViewHistory;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.buffer.ShaderStorageBufferHolder;
import net.irisshaders.iris.pathways.CenterDepthSampler;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ComputeProgram;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shadows.ShadowRenderTargets;
import net.irisshaders.iris.targets.ClearPass;
import net.irisshaders.iris.targets.CustomImage;
import net.irisshaders.iris.targets.RenderTargets;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IrisRenderingPipeline.class)
abstract class IrisNativePipelineMixin implements IrisNativeBackend.EffectOutput, IrisPipelineHistory {
  @Shadow @Final private PackDirectives packDirectives;
  @Shadow @Final private RenderTargets renderTargets;
  @Shadow private boolean initializedBlockIds;
  @Shadow @Final private CenterDepthSampler centerDepthSampler;
  @Shadow @Final private Set<CustomImage> customImages;
  @Shadow @Final private ComputeProgram[] setup;
  @Shadow @Final private ComputeProgram[] shadowComputes;
  @Shadow @Final private int shadowMapResolution;
  @Shadow private ShaderStorageBufferHolder shaderStorageBufferHolder;
  @Shadow private ShadowRenderTargets shadowRenderTargets;
  @Shadow private ImmutableList<ClearPass> shadowClearPassesFull;
  @Unique private boolean portalix$resetHistory;
  @Unique private boolean portalix$deferredComputes;
  @Unique private List<ClearPass> portalix$deferredClears;
  @Unique private Object portalix$history = new Object();

  @Override
  public int portalix$effectColorIndex() { return packDirectives.getFallbackTex(); }

  @Override
  public RenderTargets portalix$targets() { return renderTargets; }
  @Override
  public boolean portalix$blockIdsInitialized() { return initializedBlockIds; }
  @Override
  public void portalix$blockIdsInitialized(boolean value) { initializedBlockIds = value; }
  @Override
  public boolean portalix$compactPrewarm() {
    return Arrays.stream(shadowComputes).noneMatch(Objects::nonNull);
  }
  @Override
  public void portalix$bindStorage() {}
  @Override
  public Object portalix$uniformHistoryToken() { return portalix$history; }

  @Override
  public void portalix$invalidateHistory() {
    portalix$history = new Object();
    portalix$resetHistory = true;
    ((IrisTargetHistory) renderTargets).portalix$invalidateHistory();
  }

  @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/pipeline/programs/ComputeProgram;dispatch(FF)V"))
  private void portalix$deferSetup(ComputeProgram program, float width, float height, Operation<Void> original) {
    if (!IrisScene.prewarming()) original.call(program, width, height);
  }

  @Inject(method = "beginLevelRendering", at = @At("HEAD"))
  private void portalix$resetHistory(CallbackInfo ci) {
    if (!portalix$resetHistory) return;
    ((IrisViewHistory) centerDepthSampler).portalix$invalidateHistory();
    if (shaderStorageBufferHolder != null)
      ((IrisStorageHistory) (Object) shaderStorageBufferHolder).portalix$restoreInitialContents();
    for (var image : customImages) {
      if (!image.shouldClear()) image.clear();
    }
    if (shadowRenderTargets == null || shadowClearPassesFull.isEmpty()) return;
    ClearPass.executeAll(shadowClearPassesFull, new Vector4f(1));
    for (int i = 0; i < shadowRenderTargets.getRenderTargetCount(); i++) {
      var target = shadowRenderTargets.get(i);
      if (target == null) continue;
      for (int side = 0; side < 2; side++) {
        var texture = target.getTextureView(side == 1, true).texture();
        if (texture.getMipLevels() > 1)
          Iris.getRenderBackend().generateMipmaps(texture, target.allowsLinearFiltering());
      }
    }
  }

  @WrapOperation(method = "beginLevelRendering", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/pipeline/programs/ComputeProgram;dispatch(FF)V", ordinal = 0))
  private void portalix$deferShadow(ComputeProgram program, float width, float height, Operation<Void> original) {
    if (portalix$resetHistory) portalix$deferredComputes = true;
    else original.call(program, width, height);
  }

  @WrapOperation(method = "beginLevelRendering", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/targets/ClearPass;executeAll(Ljava/util/List;Lorg/joml/Vector4f;)V", ordinal = 1))
  private void portalix$deferClear(List<ClearPass> passes, Vector4f color, Operation<Void> original) {
    if (portalix$deferredComputes) portalix$deferredClears = passes;
    else original.call(passes, color);
  }

  @Inject(method = "beginLevelRendering", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/pipeline/CompositeRenderer;renderAll()V"))
  private void portalix$finishReset(CallbackInfo ci, @Local(name = "changed") boolean resized) {
    if (((IrisTargetHistory) renderTargets).portalix$consumeSetupReset() && !resized) {
      for (var program : setup) if (program != null) program.dispatch(1, 1);
    }
    if (portalix$deferredComputes) {
      for (var program : shadowComputes) {
        if (program != null) program.dispatch(shadowMapResolution, shadowMapResolution);
      }
      ClearPass.executeAll(portalix$deferredClears, new Vector4f(1));
      portalix$deferredComputes = false;
      portalix$deferredClears = null;
    }
    portalix$resetHistory = false;
  }

  @Inject(method = "finalizeLevelRendering", at = @At("TAIL"))
  private void portalix$composite(CallbackInfo ci) { IrisPortalComposite.finish(); }

  @Inject(method = "destroy", at = @At("HEAD"))
  private void portalix$release(CallbackInfo ci) {
    IrisScene.release((WorldRenderingPipeline) this);
    IrisPortalComposite.release(this);
  }
}
