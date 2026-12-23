package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumRenderVersions;
import dev.portalix.client.compat.sodium.SodiumSortPlanes;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicBSPData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.GeometryPlanes;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DynamicData.class, remap = false)
abstract class SodiumSortPlanesMixin implements SodiumSortPlanes {
  @Shadow private GeometryPlanes geometryPlanes;
  @Unique private float[][] portalix$planes;
  @Unique private Vector3dc portalix$nativeEye;

  // Sodium discards the geometry after installing its primary camera triggers. Keep only the
  // sorted partition distances needed to decide whether another eye changed BSP traversal.
  @Inject(method = "discardGeometryPlanes", at = @At("HEAD"))
  private void portalix$capture(CallbackInfo ci) {
    if (!((Object) this instanceof DynamicBSPData) || geometryPlanes == null
        || geometryPlanes.getUnaligned() != null) return;
    var aligned = geometryPlanes.getAligned();
    if (aligned == null) return;
    var planes = new float[aligned.length][];
    for (int i = 0; i < aligned.length; i++) {
      if (aligned[i] == null) continue;
      planes[i] = ((SodiumNormalPlanesAccessor) aligned[i]).portalix$distances();
      if (planes[i] == null) return;
    }
    portalix$planes = planes;
    // The initial BSP indices were already sorted by the meshing worker for this eye.
    if (!SodiumRenderVersions.SECTION_COLLECTORS)
      portalix$nativeEye = ((DynamicData) (Object) this).getInitialCameraPos();
  }

  @Override
  public float[][] portalix$sortPlanes() {
    return portalix$planes;
  }

  @Override
  public Vector3dc portalix$nativeEye() {
    return portalix$nativeEye;
  }

  @Override
  public void portalix$nativeEye(Vector3dc eye) {
    portalix$nativeEye = eye;
  }
}
