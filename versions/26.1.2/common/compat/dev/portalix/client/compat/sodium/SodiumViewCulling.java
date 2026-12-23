package dev.portalix.client.compat.sodium;

import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public interface SodiumViewCulling {
  SodiumViewCullingState portalix$cullingState();

  @Nullable SodiumCullRequest portalix$currentCullRequest();

  void portalix$withCullRequest(SodiumCullRequest request, Runnable action);

  void portalix$scheduleCull(SodiumCullRequest incoming, Consumer<SodiumCullRequest> schedule);

  void portalix$retainDestinations(Viewport viewport, boolean culling);

  void portalix$prepareView(Viewport viewport, FogParameters fog, boolean culling);

  void portalix$releaseCulling(LevelRenderer renderer);

  void portalix$exchangeCulling(LevelRenderer renderer);

  boolean portalix$viewMeshesReady(LevelRenderer renderer, CameraRenderState camera, boolean primary);

  boolean portalix$primaryOccludes(CameraRenderState camera, AABB bounds);
}
