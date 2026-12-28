package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.iris.IrisPortalScene;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.mixin.scene.GameRendererAccessor;
import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.mixin.scene.MinecraftAccessor;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.scene.PortalSceneCamera;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.state.ParticlesRenderState;
import net.minecraft.client.renderer.state.QuadParticleRenderState;
import net.minecraft.core.BlockPos;

@SuppressWarnings("try")
public final class MinecraftSceneRenderer implements AutoCloseable {
  private final IrisPortalScene iris = new IrisPortalScene();
  private final ClientLevel level;
  private final LevelRenderState state = new LevelRenderState();
  private final Map<QuadParticleGroup, QuadParticleRenderState> particles = new IdentityHashMap<>();
  private final Map<PostPass, MappableRingBuffer> postProcessBuffers = new IdentityHashMap<>();
  private final LevelRenderer renderer;
  private final LevelRenderer terrainOwner;
  private final FeatureRenderDispatcher features;
  private RenderTarget target;
  private final PerspectiveProjectionMatrixBuffer projection = new PerspectiveProjectionMatrixBuffer("Portal projection");
  private final FogRenderer fog;
  private final LightTexture lightmap;
  private final GlobalSettingsUniform globals = new GlobalSettingsUniform();
  private final CrossFrameResourcePool resources;

  public MinecraftSceneRenderer(ClientLevel level) {
    this.level = level;
    var previousFog = RenderSystem.getShaderFog();
    fog = new FogRenderer();
    RenderSystem.setShaderFog(previousFog);
    Minecraft client = Minecraft.getInstance();
    resources = ((GameRendererAccessor) client.gameRenderer).portalix$resources();
    lightmap = new LightTexture(client.gameRenderer, client);
    terrainOwner = client.levelRenderer;
    var buffers = client.renderBuffers();
    features = new FeatureRenderDispatcher(new SubmitNodeStorage(), client.getBlockRenderer(),
        buffers.bufferSource(), client.getAtlasManager(), buffers.outlineBufferSource(),
        buffers.crumblingBufferSource(), client.font);
    renderer = new LevelRenderer(client, client.getEntityRenderDispatcher(),
        client.getBlockEntityRenderDispatcher(), buffers, state, features);
    var access = (LevelRendererAccessor) renderer;
    access.portalix$level(level);
    access.portalix$sky(new SkyRenderer(client.getTextureManager(), client.getAtlasManager()));
    access.portalix$destructionProgress(((LevelRendererAccessor) terrainOwner).portalix$destructionProgress());
    access.portalix$outlineTarget(new TextureTarget("Portal outline", 1, 1, true));
    target = new TextureTarget("Portal", 1, 1, true);
  }

  public LevelRenderState state() {
    return state;
  }

  public LevelRenderer renderer() {
    return renderer;
  }

  public RenderTarget target() {
    return target;
  }

  public RenderTarget rotateHistory(RenderTarget spare) {
    var previous = target;
    target = spare != null ? spare
        : new TextureTarget("Portal history", target.width, target.height, true);
    return previous;
  }

  public LightTexture lightmap() {
    return lightmap;
  }

  public QuadParticleRenderState particleState(QuadParticleGroup group) {
    return particles.computeIfAbsent(group, ignored -> new QuadParticleRenderState());
  }

  public void retainExtractedParticles(ParticlesRenderState extracted) {
    particles.values().removeIf(group -> !extracted.particles.contains(group));
  }

  public MappableRingBuffer postProcessBuffer(PostPass pass, String name, MappableRingBuffer primary) {
    return postProcessBuffers.computeIfAbsent(pass, ignored -> new MappableRingBuffer(
        () -> name + " Portal SamplerInfo",
        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, primary.size()));
  }

  public void retarget() {
    iris.invalidateHistory();
    PortalTerrainBackend.retargetView(renderer);
  }

  public void releaseShaderView() {
    iris.close();
  }

  public void invalidateHistory() {
    iris.invalidateHistory();
  }

  public boolean exchangePrimary(boolean imageHistoryCompatible) {
    var client = Minecraft.getInstance();
    PortalTerrainBackend.exchangePrimary(renderer);
    ((SceneExtractorAccess) client.levelRenderer).portalix$invalidateView();
    ((SceneExtractorAccess) renderer).portalix$invalidateView();
    var primary = client.getMainRenderTarget();
    boolean exchangeImage = imageHistoryCompatible
        && target.width == primary.width && target.height == primary.height
        && target.getColorTexture().getFormat() == primary.getColorTexture().getFormat()
        && target.getDepthTexture().getFormat() == primary.getDepthTexture().getFormat()
        && (!IrisShaders.active() || iris.exchangePrimary());
    if (exchangeImage) {
      ((MinecraftAccessor) client).portalix$mainTarget(target);
      target = primary;
    } else {
      iris.invalidateHistory();
      IrisShaders.invalidatePrimaryHistory();
    }
    return exchangeImage;
  }

  public void terrainChanged(SectionRenderDispatcher.RenderSection section) {
    if (((LevelRendererAccessor) renderer).portalix$viewArea() != null)
      renderer.getSectionOcclusionGraph().schedulePropagationFrom(section);
  }

  public boolean isSectionVisible(BlockPos position) {
    return isSectionVisible(renderer, position);
  }

  public static boolean isSectionVisible(LevelRenderer renderer, BlockPos position) {
    return renderer.isSectionCompiledAndVisible(position);
  }

  public Binding bind() {
    return new Binding(renderer);
  }

  public static final class Binding implements AutoCloseable {
    private final LevelRenderer previous;

    private Binding(LevelRenderer renderer) {
      var client = Minecraft.getInstance();
      previous = client.levelRenderer;
      ((MinecraftAccessor) client).portalix$levelRenderer(renderer);
    }

    @Override
    public void close() {
      ((MinecraftAccessor) Minecraft.getInstance()).portalix$levelRenderer(previous);
    }
  }

  public void attachTerrain() {
    PortalTerrainBackend.attach(renderer, terrainOwner);
  }

  public void extract(DeltaTracker delta, PortalSceneCamera camera, boolean visible) {
    try (var dispatcherScope = new SceneDispatcherScope(); var irisScope = iris.extract()) {
      var client = Minecraft.getInstance();
      if (PortalSceneManager.consumeTerrainPreparationChange())
        ((SceneExtractorAccess) renderer).portalix$invalidateView();
      var access = (LevelRendererAccessor) renderer;
      access.portalix$viewDistance(client.options.getEffectiveRenderDistance());
      access.portalix$ticks(((LevelRendererAccessor) terrainOwner).portalix$ticks());
      float partial = delta.getGameTimeDeltaPartialTick(false);
      float cameraPartial = level.tickRateManager().isEntityFrozen(camera.entity())
          ? 1.0F : delta.getGameTimeDeltaPartialTick(true);
      camera.extractRenderState(state.cameraRenderState, cameraPartial);
      if (visible || !PortalTerrainBackend.usesVanillaChunkEvents()) {
        int distance = (int) Math.ceil(PortalSceneManager.fogRadius(client.options.getEffectiveRenderDistance()));
        camera.extractFog(fog, distance, delta, client.gameRenderer.getDarkenWorldAmount(partial), level);
      }
      if (!visible) {
        access.portalix$cullTerrain(camera, camera.getCullFrustum(), client.player.isSpectator());
        access.portalix$compileSections(camera);
      }
    }
  }

  public void maintain() {
    state.reset();
  }

  public void render(DeltaTracker delta, PortalSceneCamera camera, PortalEndpoint exit, int width, int height) {
    SceneClouds.shareTexture(terrainOwner, renderer);
    Minecraft client = Minecraft.getInstance();
    var access = (LevelRendererAccessor) renderer;
    var outline = access.portalix$outlineTarget();
    var descriptor = new RenderTargetDescriptor(width, height, true, 0);
    if (target.width != width || target.height != height) {
      var previous = target;
      target = resources.acquire(descriptor);
      releaseTarget(previous);
    }
    if (outline.width != width || outline.height != height) {
      access.portalix$outlineTarget(resources.acquire(descriptor));
      releaseTarget(outline);
    }
    var oldProjection = RenderSystem.getProjectionMatrixBuffer();
    var oldProjectionType = RenderSystem.getProjectionType();
    var oldFog = RenderSystem.getShaderFog();
    var oldGlobals = RenderSystem.getGlobalSettingsUniform();
    var oldColor = RenderSystem.outputColorTextureOverride;
    var oldDepth = RenderSystem.outputDepthTextureOverride;
    try (var dispatcherScope = new SceneDispatcherScope(); var irisScope = iris.begin()) {
      RenderSystem.outputColorTextureOverride = null;
      RenderSystem.outputDepthTextureOverride = null;
      var cameraState = camera.portalix$state();
      var options = client.options;
      globals.update(target.width, target.height, options.glintStrength().get(), level.getGameTime(), delta,
          options.menuBackgroundBlurriness().get(), camera, options.textureFiltering().get() == TextureFilteringMethod.RGSS);
      float partial = delta.getGameTimeDeltaPartialTick(false);
      SceneLightmapState.update(client, lightmap, partial);
      RenderSystem.setProjectionMatrix(projection.getBuffer(cameraState.projectionMatrix), ProjectionType.PERSPECTIVE);
      PortalClipping.begin(cameraState.projectionMatrix, cameraState.viewRotationMatrix, cameraState.pos, exit);
      renderer.renderLevel(resources, delta, ((GameRendererAccessor) client.gameRenderer).portalix$renderBlockOutline(),
          camera, cameraState.viewRotationMatrix, cameraState.projectionMatrix, cameraState.projectionMatrix,
          fog.getBuffer(FogRenderer.FogMode.WORLD), cameraState.fogColor, true);
      renderer.doEntityOutline();
      renderer.endFrame();
      features.getSubmitNodeStorage().endFrame();
      features.endFrame();
      fog.endFrame();
    } finally {
      PortalClipping.end();
      RenderSystem.setProjectionMatrix(oldProjection, oldProjectionType);
      RenderSystem.setShaderFog(oldFog);
      RenderSystem.setGlobalSettingsUniform(oldGlobals);
      RenderSystem.outputColorTextureOverride = oldColor;
      RenderSystem.outputDepthTextureOverride = oldDepth;
    }
  }

  private void releaseTarget(RenderTarget target) {
    resources.release(new RenderTargetDescriptor(target.width, target.height, true, 0), target);
  }

  public void release() {
    PortalFrameTerrainBudget.release(renderer);
    iris.close();
    PortalTerrainBackend.detach(renderer);
    renderer.getVisibleSections().clear();
    ((LevelRendererAccessor) renderer).portalix$nearbySections().clear();
  }

  @Override
  public void close() {
    release();
    renderer.close();
    features.close();
    target.destroyBuffers();
    projection.close();
    fog.close();
    lightmap.close();
    globals.close();
    postProcessBuffers.values().forEach(MappableRingBuffer::close);
    postProcessBuffers.clear();
  }
}
