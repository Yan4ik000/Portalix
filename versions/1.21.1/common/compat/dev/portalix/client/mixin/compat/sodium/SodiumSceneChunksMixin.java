package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumTerrainIntegration;
import dev.portalix.client.compat.sodium.SodiumTerrainMeshes;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.Camera;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SodiumWorldRenderer.class, remap = false)
abstract class SodiumSceneChunksMixin {
  @Inject(method = {"unloadLevel", "initRenderer"}, at = @At("HEAD"))
  private void portalix$clearViews(CallbackInfo ci) {
    SodiumTerrainIntegration.clear();
  }

  // Iris also calls setupTerrain for shadows. Switching this vector to the remote
  // eye and back triggers two world-wide translucent sorts per portal per frame.
  // Culling still uses the real camera and viewport for each pass.
  @ModifyVariable(method = "setupTerrain", at = @At("STORE"), ordinal = 0)
  private Vector3d portalix$sortCamera(Vector3d position) {
    if (!PortalSceneManager.isPortalView()) return position;
    var eye = PortalSceneFrame.primaryState().pos;
    return new Vector3d(eye.x, eye.y, eye.z);
  }

  @WrapMethod(method = "setupTerrain")
  private void portalix$setupView(Camera camera, Viewport viewport, boolean spectator,
      boolean immediate, Operation<Void> original) {
    if (IrisShaders.shadowPass()) {
      // Sodium can no longer infer a view change from the sort position.
      if (PortalSceneManager.isPortalView()) SodiumWorldRenderer.instance().scheduleTerrainUpdate();
      original.call(camera, viewport, spectator, immediate);
      return;
    }
    SodiumTerrainIntegration.prepare(camera, () -> {
      var manager = ((SodiumWorldRendererAccessor) this).portalix$sections();
      var meshes = (SodiumTerrainMeshes.Access) manager;
      int before = meshes.portalix$meshRevision();
      original.call(camera, viewport, spectator, immediate);
      // Sodium 0.6 builds its draw lists before uploading. The first block in an
      // empty section needs that section in the list as soon as the entity retires.
      if (meshes.portalix$meshRevision() != before && manager.needsUpdate())
        manager.update(camera, viewport, spectator);
    });
  }
}
