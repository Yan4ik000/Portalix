package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.iris.IrisPortalScene;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.mixin.scene.GameRendererAccessor;
import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.mixin.scene.MinecraftAccessor;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.scene.PortalSceneCamera;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

@SuppressWarnings("try")
public final class MinecraftSceneRenderer implements AutoCloseable {
  private final IrisPortalScene iris = new IrisPortalScene();
  private final LevelRenderer renderer;
  private final LevelRenderer terrainOwner;
  // Extraction does not draw. Allocate the attachments directly at the first raster size.
  private final RenderTarget target = new RenderTarget(true) {};
  private boolean initialized;
  private boolean transparency;
  private boolean renderedClouds;

  public static final class ViewRenderer extends LevelRenderer {
    private ViewRenderer(Minecraft client) {
      super(client, client.getEntityRenderDispatcher(), client.getBlockEntityRenderDispatcher(), client.renderBuffers());
    }
  }

  public MinecraftSceneRenderer(ClientLevel level) {
    var client = Minecraft.getInstance();
    terrainOwner = client.levelRenderer;
    renderer = new ViewRenderer(client);
    var access = (LevelRendererAccessor) renderer;
    var primary = (LevelRendererAccessor) terrainOwner;
    access.portalix$level(level);
    access.portalix$destructionProgress(primary.portalix$destructionProgress());
    access.portalix$globalEntities(primary.portalix$globalEntities());
    // These meshes are generated once by the primary renderer and only read by renderSky.
    // Cloud vertices depend on the camera and stay private to each renderer.
    access.portalix$stars(primary.portalix$stars());
    access.portalix$sky(primary.portalix$sky());
    access.portalix$darkSky(primary.portalix$darkSky());
  }

  public LevelRenderer renderer() {
    return renderer;
  }

  public RenderTarget target() {
    return target;
  }

  private RenderTarget createHistory() {
    try (var ignored = new FramebufferState()) {
      var image = new RenderTarget(true) {
        @Override
        public void destroyBuffers() {
          // Releasing an idle view must not unbind the current camera's draw target.
          try (var state = new FramebufferState()) {
            super.destroyBuffers();
          }
        }
      };
      image.resize(target.width, target.height, Minecraft.ON_OSX);
      return image;
    }
  }

  public RenderTarget rotateHistory(RenderTarget image) {
    // The outline and Fabulous post chains retain the original framebuffer on 1.21.1.
    if (image == null) image = createHistory();
    try (var ignored = new FramebufferState()) {
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
      GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, image.frameBufferId);
      GL30.glBlitFramebuffer(0, 0, target.width, target.height, 0, 0, target.width, target.height,
          GL30.GL_COLOR_BUFFER_BIT | GL30.GL_DEPTH_BUFFER_BIT, GL30.GL_NEAREST);
    }
    return image;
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

  public boolean exchangePrimary(boolean compatible, boolean hidden) {
    PortalTerrainBackend.exchangePrimary(renderer);
    // PostChain retains the target it was constructed with, so only swap history owned by Iris.
    var primary = ((MinecraftAccessor) Minecraft.getInstance()).portalix$mainTarget();
    boolean fullSize = target.width == primary.width && target.height == primary.height;
    if (hidden) iris.close();
    if ((hidden || compatible && fullSize) && IrisShaders.active() && iris.exchangePrimary()) return true;
    iris.invalidateHistory();
    IrisShaders.invalidatePrimaryHistory();
    return false;
  }

  public boolean isSectionVisible(BlockPos position) {
    return isSectionVisible(renderer, position);
  }

  public static boolean isSectionVisible(LevelRenderer renderer, BlockPos position) {
    return renderer.isSectionCompiled(position);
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
    var client = Minecraft.getInstance();
    var access = (LevelRendererAccessor) renderer;
    access.portalix$viewDistance(client.options.getEffectiveRenderDistance());
    access.portalix$ticks(((LevelRendererAccessor) terrainOwner).portalix$ticks());
    float partial = client.level.tickRateManager().isEntityFrozen(camera.getEntity())
        ? 1 : delta.getGameTimeDeltaPartialTick(true);
    camera.partialTick(partial);
    access.portalix$frustum(camera.getCullFrustum());
    camera.markExtracted();
    if (!visible) {
      try (var ignored = iris.extract()) {
        access.portalix$cullTerrain(camera, camera.getCullFrustum(), false, client.player.isSpectator());
        access.portalix$compileSections(camera);
      }
    }
  }

  // Hidden views already cull terrain and compile sections during extract().
  public void maintain() {}

  public void prepareTarget() {
    try (var ignored = new FramebufferState()) {
      prepareTarget(1, 1, Minecraft.useShaderTransparency());
    }
  }

  private boolean prepareTarget(int width, int height, boolean fabulous) {
    boolean resize = target.width != width || target.height != height;
    if (resize) target.resize(width, height, Minecraft.ON_OSX);
    if (!initialized || fabulous != transparency) {
      if (!initialized) renderer.initOutline();
      renderer.graphicsChanged();
      transparency = fabulous;
      initialized = true;
    }
    if (resize) renderer.resize(width, height);
    return resize;
  }

  public void render(DeltaTracker delta, PortalSceneCamera camera, PortalEndpoint exit, int width, int height) {
    var client = Minecraft.getInstance();
    var main = ((MinecraftAccessor) client).portalix$mainTarget();
    var state = camera.portalix$state();
    var oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
    var sorting = RenderSystem.getVertexSorting();
    try {
      boolean fabulous = Minecraft.useShaderTransparency();
      boolean resize = prepareTarget(width, height, fabulous);
      // Fabulous composites the clouds target even when renderLevel stops clearing it.
      // Keep this flag across scene reuse, just like the target itself.
      var clouds = fabulous ? renderer.getCloudsTarget() : null;
      boolean drawClouds = clouds != null && client.options.getCloudsType() != CloudStatus.OFF;
      if (!resize && renderedClouds && !drawClouds && clouds != null) clouds.clear(Minecraft.ON_OSX);
      renderedClouds = drawClouds;
      target.bindWrite(true);
      RenderSystem.setProjectionMatrix(state.projectionMatrix, VertexSorting.DISTANCE_TO_ORIGIN);
      PortalClipping.begin(state.projectionMatrix, state.viewRotationMatrix, state.pos, exit);
      try (var ignored = iris.begin()) {
        var game = client.gameRenderer;
        renderer.renderLevel(delta, ((GameRendererAccessor) game).portalix$renderBlockOutline(),
            camera, game, game.lightTexture(), state.viewRotationMatrix, state.projectionMatrix);
        PortalClipping.without(renderer::doEntityOutline);
      }
    } finally {
      PortalClipping.end();
      RenderSystem.setProjectionMatrix(oldProjection, sorting);
      main.bindWrite(true);
    }
  }

  public void release() {
    PortalFrameTerrainBudget.release(renderer);
    iris.close();
    PortalTerrainBackend.detach(renderer);
    if (renderer instanceof PortalTranslucentIndices.Access terrain) terrain.portalix$indices().close();
    var access = (LevelRendererAccessor) renderer;
    access.portalix$visibleSections().clear();
    access.portalix$frustum(null);
  }

  @Override
  public void close() {
    try (var ignored = new FramebufferState()) {
      release();
      var access = (LevelRendererAccessor) renderer;
      access.portalix$stars(null);
      access.portalix$sky(null);
      access.portalix$darkSky(null);
      renderer.close();
      if (access.portalix$clouds() != null) access.portalix$clouds().close();
      if (target.frameBufferId >= 0) target.destroyBuffers();
    }
  }
}
