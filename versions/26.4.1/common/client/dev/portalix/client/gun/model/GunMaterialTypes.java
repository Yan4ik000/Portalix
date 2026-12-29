package dev.portalix.client.gun.model;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.minecraft.GunVertexAbi;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.render.PortalPipelines;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class GunMaterialTypes {
  private static final RenderPipeline ICON =
      PortalPipelines.emissive(null)
          .withLocation(PortalixMod.id("pipeline/icon"))
          .withDepthStencilState(DepthStencilState.DEFAULT)
          .withFragmentShader(PortalixMod.id("core/gun_icon"))
          .withShaderDefine("NO_OVERLAY")
          .withShaderDefine("NO_CARDINAL_LIGHTING")
          .withColorTargetState(ColorTargetState.DEFAULT)
          .withCull(false)
          .build();
  private static final Map<Identifier, RenderType> icons = new HashMap<>();
  private static final RenderPipeline SOLID = RenderPipelines.entity(
      new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.SOLID, null));
  private static final RenderPipeline WORLD = PipelineVariant.builder(SOLID)
      .withLocation(PortalixMod.id("pipeline/world"))
      .withCull(false)
      .build();
  private static final Function<OitStage, RenderPipeline> EYES = PortalPipelines.variants(stage ->
      RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.EYES, stage)));
  private static final Map<Identifier, RenderType> worlds = new HashMap<>();
  private static final Map<Identifier, RenderType> emissiveTypes = new HashMap<>();
  private static final Function<OitStage, RenderPipeline> ADDITIVE =
      PortalPipelines.variants(GunMaterialTypes::additiveEntity);
  private static final Map<Identifier, RenderType> additiveTypes = new HashMap<>();
  private static final RenderPipeline INDICATOR =
      RenderPipeline.builder()
          .withLocation(PortalixMod.id("pipeline/gun_indicator"))
          .withVertexShader(PortalixMod.id("core/gun_indicator"))
          .withFragmentShader(PortalixMod.id("core/gun_indicator"))
          .withShaderDefine("PORTALIX_TOWARD_CAMERA", 1)
          .withBindGroupLayout(BindGroupLayouts.PROJECTION)
          .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
          .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
          .withVertexBinding(0, GunVertexAbi.FORMAT.vertex())
          .withPrimitiveTopology(PrimitiveTopology.QUADS)
          .withColorTargetState(new ColorTargetState(
              Optional.of(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)),
              ColorTargetState.WRITE_COLOR))
          .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
          .withCull(false)
          .build();
  private static final Map<Identifier, RenderType> indicators = new HashMap<>();

  private GunMaterialTypes() {}

  public static GuiPipeline hudTexture() {
    return GuiPipeline.TEXTURED;
  }

  static RenderType world(Identifier texture) {
    return worlds.computeIfAbsent(
        texture,
        t ->
            RenderType.create(
                "portalix_world",
                entitySetup(stage -> WORLD, t).createRenderSetup()));
  }

  static RenderType icon(Identifier texture) {
    return icons.computeIfAbsent(
        texture,
        t ->
            RenderType.create(
                "portalix_icon",
                entitySetup(stage -> ICON, t).createRenderSetup()));
  }

  static RenderType emissive(Identifier texture) {
    return emissiveTypes.computeIfAbsent(
        texture,
        t ->
            RenderType.create(
                "portalix_emissive",
                entitySetup(EYES, t)
                    .sortOnUpload().createRenderSetup()));
  }

  static RenderType additive(Identifier texture) {
    return additiveTypes.computeIfAbsent(
        texture,
        t -> RenderType.create(
            "portalix_gun_additive",
            entitySetup(ADDITIVE, t).createRenderSetup()));
  }

  static RenderType indicator(Identifier texture) {
    return indicators.computeIfAbsent(texture, t -> RenderType.create(
        "portalix_gun_indicator",
        RenderSetup.nonOitBuilder(INDICATOR).withTexture("Sampler0", t).createRenderSetup()));
  }

  private static RenderSetup.RenderSetupBuilder entitySetup(
      Function<OitStage, RenderPipeline> pipeline, Identifier texture) {
    // Iris shadow programs consume the complete entity sampler ABI, including emissive materials.
    return RenderSetup.builder(pipeline)
        .withTexture("Sampler0", texture)
        .useOverlay()
        .useLightmap();
  }

  private static RenderPipeline additiveEntity(OitStage stage) {
    var builder = PortalPipelines.emissive(stage)
        .withLocation(PortalixMod.id("pipeline/additive" + (stage == null ? "" : "_" + stage.ordinal())))
        .withShaderDefine("NO_OVERLAY")
        .withShaderDefine("NO_CARDINAL_LIGHTING")
        .withCull(false);
    if (stage == null) {
      builder.withColorTargetState(
          new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE)))
          .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
    } else {
      builder.withShaderDefine("OIT_ADDITIVE");
    }
    return builder.build();
  }

  public static RenderPipeline indicatorPipeline() {
    return INDICATOR;
  }

  public static void registerPipelines(Consumer<PipelineCache.Key> register, boolean oit) {
    var target = RenderPassLayouts.COLOR_DEPTH.subpass(0);
    register.accept(new PipelineCache.Key(ICON, target));
    register.accept(new PipelineCache.Key(WORLD, target));
    register.accept(new PipelineCache.Key(INDICATOR, target));
    register.accept(new PipelineCache.Key(ADDITIVE.apply(null), target));
    GunMeshMaterials.register(register, stage -> ICON, false);
    GunMeshMaterials.register(register, stage -> SOLID, false);
    GunMeshMaterials.register(register, stage -> WORLD, false);
    GunMeshMaterials.register(register, EYES, oit);
    GunMeshMaterials.register(register, ADDITIVE, oit);
  }

  public static void clear() {
    icons.clear();
    worlds.clear();
    emissiveTypes.clear();
    additiveTypes.clear();
    indicators.clear();
  }
}
