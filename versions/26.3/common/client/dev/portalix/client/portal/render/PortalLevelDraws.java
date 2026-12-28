package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.platform.ModPresence;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.jspecify.annotations.Nullable;

public final class PortalLevelDraws {
  private static final boolean NEOFORGE = ModPresence.INSTANCE.isLoaded("neoforge");
  private static final ScopedValue<PortalLevelDraws> CURRENT = ScopedValue.newInstance();
  private final List<Runnable> solid = new ArrayList<>();
  private final List<Runnable> beforeOit = new ArrayList<>();
  private final List<Runnable> afterTerrain = new ArrayList<>();
  private OitLight oitLight;
  private Runnable releaseOitLight;
  private OitPortalRefraction oitRefraction;
  private GraphicsResourceAllocator resources;

  public void render(GraphicsResourceAllocator resources, CameraRenderState camera, Runnable render) {
    if (!PortalSceneManager.isPortalView())
      PortalSceneManager.render(Minecraft.getInstance().getDeltaTracker(), camera.viewRotationMatrix, false);
    var shaders = ShaderBackend.INSTANCE;
    this.resources = resources;
    try {
      ScopedValue.where(CURRENT, this).run(() -> {
        if (shaders == null) render.run();
        else shaders.renderLevel(render);
      });
    } finally {
      solid.clear();
      beforeOit.clear();
      afterTerrain.clear();
      oitLight = null;
      try {
        if (oitRefraction != null) {
          var refraction = oitRefraction;
          oitRefraction = null;
          refraction.close();
        }
      } finally {
        var release = releaseOitLight;
        releaseOitLight = null;
        this.resources = null;
        if (release != null) release.run();
      }
    }
  }

  static void solid(Runnable draw) {
    CURRENT.get().solid.add(draw);
  }

  public static void afterTerrain(Runnable draw) {
    CURRENT.get().afterTerrain.add(draw);
  }

  public static void releaseOitLightAfterRender(Runnable release) {
    CURRENT.get().releaseOitLight = release;
  }

  static void beforeOit(Runnable draw) {
    CURRENT.get().beforeOit.add(draw);
  }

  public static @Nullable RenderPass finishSolid(RenderPass pass) {
    if (CURRENT.get().solid.isEmpty()) return null;
    // Fabric can flush at the start of OIT. NeoForge posts AfterOpaqueFeatures with this pass.
    if (!NEOFORGE && Minecraft.getInstance().gameRenderer.useImprovedTransparency()) return null;
    pass.close();
    drawSolid();
    return resume("After portal surfaces");
  }

  public static @Nullable RenderPass finishTerrain(RenderPass pass) {
    if (CURRENT.get().afterTerrain.isEmpty()) return null;
    pass.close();
    drawAfterTerrain();
    return resume("Weather and clouds");
  }

  private static RenderPass resume(String label) {
    var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var pass = PortalSurfacePipelines.begin(label, target.getColorTextureView(), target.getDepthTextureView());
    RenderSystem.bindDefaultUniforms(pass);
    return pass;
  }

  private record OitLight(PortalScreenRegion bounds, Consumer<OitInputs> draw) {}

  public static void oitLight(PortalScreenRegion bounds, Consumer<OitInputs> draw) {
    CURRENT.get().oitLight = new OitLight(bounds, draw);
  }

  static @Nullable PortalScreenRegion oitLightBounds() {
    var light = CURRENT.get().oitLight;
    return light == null ? null : light.bounds;
  }

  static GraphicsResourceAllocator resources() {
    return CURRENT.get().resources;
  }

  public static void drawOitLight(LevelTargetBundle targets) {
    if (oitLightBounds() != null) drawOitLight(targets, targets.main.get().getDepthTextureView());
  }

  static void drawOitLight(LevelTargetBundle targets, GpuTextureView opaqueDepth) {
    var draws = CURRENT.get();
    draws.oitLight.draw.accept(oitInputs(targets, opaqueDepth));
    draws.oitLight = null;
  }

  static void captureRefraction(RenderTarget target, List<OitPortalRefraction.Wave> waves) {
    var draws = CURRENT.get();
    draws.oitRefraction = new OitPortalRefraction(draws.resources, target, waves);
    draws.oitRefraction.captureOpaque();
  }

  public static @Nullable OitRefractionLayers refractionLayers() {
    if (!CURRENT.isBound()) return null;
    var refraction = CURRENT.get().oitRefraction;
    return refraction == null ? null : refraction.layers();
  }

  public static void drawOitRefraction(LevelTargetBundle targets) {
    var draws = CURRENT.get();
    var refraction = draws.oitRefraction;
    if (refraction == null) return;
    draws.oitRefraction = null;
    try (refraction) {
      var inputs = oitInputs(targets, targets.main.get().getDepthTextureView());
      refraction.draw(inputs.depthBounds(), inputs.transmittance(), targets.accumulate.get().getColorTextureView());
    }
  }

  private static OitInputs oitInputs(LevelTargetBundle targets, GpuTextureView opaqueDepth) {
    return new OitInputs(opaqueDepth,
        targets.depthBoundsCulled.get().getColorTextureView(),
        targets.transmittance.stream().map(handle -> handle.get().getColorTextureView()).toList());
  }

  public record OitInputs(
      GpuTextureView opaqueDepth, GpuTextureView depthBounds, List<GpuTextureView> transmittance) {}

  public static void drawSolid() {
    var draws = CURRENT.get().solid;
    draws.forEach(Runnable::run);
    draws.clear();
  }

  public static void drawBeforeOit() {
    var draws = CURRENT.get().beforeOit;
    draws.forEach(Runnable::run);
    draws.clear();
  }

  public static void drawAfterTerrain() {
    var draws = CURRENT.get().afterTerrain;
    draws.forEach(Runnable::run);
    draws.clear();
  }
}
