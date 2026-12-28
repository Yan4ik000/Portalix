package dev.portalix.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.iris.IrisEffectPipelines;
import dev.portalix.client.portal.render.PortalScreenRegion;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import org.joml.Vector4f;

public final class ShotLightPass {
  static final String TRANSMITTANCE = "Coeff";
  private static final String VERTEX_SHADER = "core/screenquad";
  private static final RenderPipeline COMPOSITE =
      RenderPipeline.builder()
          .withLocation(PortalixMod.id("pipeline/shot_light_composite"))
          .withVertexShader(VERTEX_SHADER)
          .withFragmentShader(PortalixMod.id("core/shot_light_composite"))
          .withBindGroupLayout(
              BindGroupLayout.builder()
                  .withUniform("Background", UniformType.COMBINED_IMAGE_SAMPLER)
                  .withUniform("Light", UniformType.COMBINED_IMAGE_SAMPLER)
                  .build())
          .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
          .withColorTargetState(ColorTargetState.DEFAULT)
          .withCull(false)
          .build();

  private ShotLightPass() {}

  public static String[] vanillaShaderResources() {
    return new String[] {"shaders/" + VERTEX_SHADER + ".vsh"};
  }

  public static void registerPipelines(Consumer<RenderPipeline> register) {
    register.accept(COMPOSITE);
  }

  public static void visitEffectPipelines(Consumer<RenderPipeline> visitor) {
    visitor.accept(COMPOSITE);
  }

  static PortalScreenRegion scissor() {
    var state = RenderSystem.getScissorStateForRenderTypeDraws();
    return state.enabled() ? new PortalScreenRegion(state.x(), state.y(), state.width(), state.height()) : null;
  }

  static void warmup() {
    RenderSystem.getCompiledPipeline(COMPOSITE);
  }

  static RenderPass light(CommandEncoder encoder, GpuTextureView color, GpuTextureView depth,
      RenderPass.RenderArea region) {
    return encoder.createRenderPass(() -> "Portal shot light", color, Optional.of(new Vector4f()),
        depth, OptionalDouble.empty(), region);
  }

  static RenderPass composite(CommandEncoder encoder, GpuTextureView color) {
    return encoder.createRenderPass(() -> "Portal shot light composite", color, Optional.empty());
  }

  static void bindComposite(RenderPass pass, GpuFormat format) {
    pass.setPipeline(RenderSystem.getCompiledPipeline(IrisEffectPipelines.pipeline(COMPOSITE, format)));
  }
}
