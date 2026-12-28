package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.portalix.client.compat.iris.IrisEffectDraw;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(PreparedRenderType.class)
abstract class IrisEffectDrawMixin {
  @Shadow public abstract RenderPipeline pipeline();

  @WrapMethod(method = "drawFromBuffer")
  private void portalix$effectTarget(ExecuteInfo geometry, RenderPass pass, Operation<Void> original) {
    var shader = pipeline().getShaders().get(ShaderType.VERTEX);
    if (!IrisEffectDraw.defer((PreparedRenderType) (Object) this, geometry, shader))
      original.call(geometry, pass);
  }
}
